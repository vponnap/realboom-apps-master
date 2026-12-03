# Postgres backup and restore

The RealBoom stack keeps every service's database in one Postgres container (`realboom-postgres-container`), and the attendance stack has its own (`attendancetracker-postgres-container`). On 17 Oct 2026 the RealBoom container's data was lost during a disk cleanup, so **a backup that is copied off the server, and a restore you have actually tried, are required for the pilot.**

`scripts/pg-backup.sh` dumps every database and role with `pg_dumpall`, compresses it, checks the file, removes copies older than 14 days, and can copy the file to S3.

## 1. Install it on the server

```bash
# copy the script from the repo (or git pull on the server), then:
sudo install -m 755 scripts/pg-backup.sh /usr/local/bin/pg-backup
mkdir -p ~/pg-backups

# first run by hand; PG_USER is the user of the Jenkins credential realboom_postgres_creds
PG_USER=<username> pg-backup
ls -lh ~/pg-backups
```

## 2. Schedule it (nightly at 02:00)

```bash
crontab -e
```
```
0 2 * * * PG_USER=<username> S3_URI=s3://<bucket>/pg/realboom/ PING_URL=<healthcheck-url> /usr/local/bin/pg-backup >> /var/log/pg-backup.log 2>&1
# attendance stack, if it runs on the same server
10 2 * * * PG_CONTAINER=attendancetracker-postgres-container PG_USER=<username> S3_URI=s3://<bucket>/pg/attendance/ /usr/local/bin/pg-backup >> /var/log/pg-backup.log 2>&1
```
(`sudo touch /var/log/pg-backup.log && sudo chown $USER /var/log/pg-backup.log` first.)

**Keep a copy off the server.** A backup on the same disk is lost with the disk. Use an S3 bucket in the same account:
1. Create the bucket (block public access on, versioning on) and add a lifecycle rule that expires objects after 30–90 days.
2. Give the EC2 instance an IAM role that may only `s3:PutObject` to that prefix, and install the AWS CLI (`sudo apt install -y awscli`).
3. Set `S3_URI` in the cron line as above.

**Know when a backup fails.** `PING_URL` calls a "dead man's switch" (for example a free healthchecks.io check set to expect a ping every 24 hours); if the ping stops, you get an e-mail. Without it a broken cron job fails silently.

## 3. Restore drill (do this before the pilot, then every month)

Never test on the live container. Restore into a throwaway one:

```bash
f=$(ls -t ~/pg-backups/realboom-postgres-container_*.sql.gz | head -1)
docker run -d --name pg-restore-test -e POSTGRES_PASSWORD=test postgres:16
sleep 15
gunzip -c "$f" | docker exec -i pg-restore-test psql -U postgres -v ON_ERROR_STOP=0 > /tmp/restore.log 2>&1
docker exec pg-restore-test psql -U postgres -c '\l'                      # your realboom_* databases are listed
docker exec pg-restore-test psql -U postgres -d realboom_matrimonial -c '\dt' | head   # tables are there
docker exec pg-restore-test psql -U postgres -d realboom_uam -c 'select count(*) from uam_users;'   # a real row count
docker rm -f pg-restore-test
```
Pass when the databases and tables are there and the counts look right. Errors such as `role "<user>" already exists` for the built-in role are normal; anything else in `/tmp/restore.log` needs a look.

## 4. Restoring for real

1. Stop the services that use the database (or at least the matrimony API and UAM) so nothing writes during the restore.
2. Make sure the Postgres container exists and uses the named volume (`realboom_pgdata`): `docker volume ls`.
3. `gunzip -c <backup>.sql.gz | docker exec -i realboom-postgres-container psql -U <username>` (into an empty cluster; for a damaged one, recreate the container on a fresh volume first).
4. Start the services and run sections A1, A4 and D1 of `docs/PILOT_TEST_SCRIPT.md`.

How much you can lose: up to one day of data (nightly dump). If that is too much for the pilot, run the cron job every 6 hours, or ask for WAL archiving.
