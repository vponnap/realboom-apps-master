# Docker CPU, memory and dump cheatsheet

Commands for checking CPU and memory use of the RealBoom containers and for gathering data when one misbehaves. Replace `<c>` with a container name such as `realboom-prod-registry`. Run them on the Docker host.

Check a command on one container before putting it in a script.

## 1. Live CPU and memory

```bash
docker stats --no-stream                       # one snapshot of every container
docker stats --no-stream --format "table {{.Name}}\t{{.CPUPerc}}\t{{.MemUsage}}\t{{.MemPerc}}"
docker stats <c>                               # live view of one container
nproc                                          # host cores (4 on the production host)
free -h                                        # host memory
```

- **CPU%** is per core. 100% is one full core, and the total can reach 400% on 4 cores.
- **MemPerc** is measured against the container's limit. Keep it below about 50% for headroom.

## 2. Configured limits and restarts

```bash
docker inspect <c> --format 'mem={{.HostConfig.Memory}} swap={{.HostConfig.MemorySwap}} cpus={{.HostConfig.NanoCpus}}'
docker inspect <c> --format 'restarts={{.RestartCount}} oom={{.State.OOMKilled}} started={{.State.StartedAt}}'
docker inspect -f '{{.State.Pid}}' <c>         # host PID of the container
for c in $(docker ps -q); do docker inspect -f '{{.Name}} pid={{.State.Pid}}' $c; done
```

- `NanoCpus` of 1500000000 means 1.5 cores.
- `OOMKilled=true` means the kernel killed the container for exceeding its memory limit.

## 3. CPU throttling (the evidence for raising cores)

```bash
cat /sys/fs/cgroup/system.slice/docker-$(docker inspect -f '{{.Id}}' <c>).scope/cpu.stat
```

- `nr_periods` and `nr_throttled`: throttled divided by periods is the share of time the container hit its CPU cap.
- `usage_usec`: read it twice, 10 seconds apart. (difference / 10,000,000) is the average cores used.
- Raise the CPU limit only when throttling stays above about 5-10% and the load is real work.

Path note: this is the cgroup v2 layout. Inside a container the same files are directly under `/sys/fs/cgroup/`.

## 4. Memory detail and out-of-memory (OOM) evidence

```bash
cat /sys/fs/cgroup/system.slice/docker-<fullid>.scope/memory.current   # bytes in use
cat /sys/fs/cgroup/system.slice/docker-<fullid>.scope/memory.max       # the limit
cat /sys/fs/cgroup/system.slice/docker-<fullid>.scope/memory.events    # oom_kill counter
docker logs <c> 2>&1 | grep -c OutOfMemoryError                        # Java OOM count in logs
docker logs --since 1h <c> 2>&1 | grep -c OutOfMemoryError
dmesg -T | grep -i -E "oom|killed process"                             # kernel OOM kills
```

- A Java `OutOfMemoryError` in the logs means the heap is too small.
- An `oom_kill` in `memory.events` or `dmesg` means the container limit is too small.
- These are different problems with different fixes.
- The JVM startup flags `ExitOnOutOfMemoryError` and `HeapDumpOnOutOfMemoryError` contain the text "OutOfMemoryError" but are not errors. Exclude them when you grep (the Grafana log-OOM alert does).

## 5. Change a limit on a running container (no redeploy)

```bash
docker update --memory=1536m --memory-swap=1536m <c>
docker update --cpus=1.5 <c>
```

The change is lost on the next Jenkins deploy, so also change `MEM_LIMIT` or `CPU_LIMIT` in that service's Jenkinsfile.

## 6. Where the CPU is going

```bash
docker top <c>                                 # processes inside
docker exec <c> top -b -n1 -H | head -30       # busiest threads (if top exists)
top -H -p <host-pid>                           # per-thread CPU from the host
```

To map a hot thread to a Java thread name:

```bash
printf '%x\n' <thread-id>                      # decimal thread id to hex
# then find "nid=0x<hex>" in the thread dump
```

## 7. Java thread dumps and heap data

```bash
docker exec <c> jcmd 1 Thread.print > threads.txt     # thread dump
docker exec <c> jstack 1 > threads.txt                # alternative
docker exec <c> kill -3 1                             # if no jcmd: the dump goes to docker logs
docker logs <c> 2>&1 | tail -n 500 > threads.txt

docker exec <c> jcmd 1 GC.heap_info                   # heap used and committed
docker exec <c> jcmd 1 GC.class_histogram | head -30  # what fills the heap
docker exec <c> jcmd 1 GC.heap_dump /tmp/heap.hprof   # full heap dump (pauses the app)
docker cp <c>:/tmp/heap.hprof ./heap.hprof
```

- Take 3 thread dumps about 10 seconds apart. One dump is a snapshot; three show what is stuck or busy.
- Heap dumps are large and can contain personal data. Handle and delete them carefully.
- Slim JRE images may not have `jcmd`. Use `kill -3 1` then.

## 8. Logs and network

```bash
docker logs --tail 200 -f <c>
docker logs --since 30m <c> 2>&1 | grep -i error | head
docker inspect <c> --format '{{json .NetworkSettings.Ports}}'
sudo tcpdump -i any -nn -c 200 port 8761              # traffic into the registry
```

## 9. Disk

```bash
docker system df
docker ps -a --size
```

## Rules of thumb

| Check | Healthy | Act when |
|---|---|---|
| MemPerc | below 50% | above 70-80% steadily |
| `nr_throttled` / `nr_periods` | below 5% | above 10% |
| `oom_kill` / `OOMKilled` | 0 | any |
| `RestartCount` | stable | climbing |

Where the limits are set: each service's `Devops/Jenkins-files/realboom/<Env>/<Service>/Jenkinsfile` (`MEM_LIMIT`, `CPU_LIMIT`). JVM heap is a percentage of the container limit (`MaxRAMPercentage`), so it grows and shrinks with `MEM_LIMIT`.
