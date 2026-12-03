# Filling the Jenkins credentials by script

`load-jenkins-credentials.groovy` creates (or updates) every credential the jobs need, from a properties file that exists only on the
Jenkins server, so nobody types secrets into the Jenkins screens one by one. The ids and their kinds are the ones in
`Develop/`, `QA/CREDENTIALS.md`, `UAT/CREDENTIALS.md` and `Production/CREDENTIALS.md`.

| File | For the Jenkins of |
|---|---|
| `dev.properties.example` | Develop (the old `realboom_*` ids) |
| `qa.properties.example` | QA (`realboom_qa_*`) |
| `uat.properties.example` | UAT (`realboom_uat_*`) |
| `prod.properties.example` | Production (`realboom_prod_*`) |

## Steps (once per Jenkins server)

1. Copy the example for that server to the server, outside the workspace, and lock it down:
   ```
   scp prod.properties.example ubuntu@<server>:/tmp/prod.properties
   ssh ubuntu@<server> 'sudo mkdir -p /var/lib/jenkins/credentials && sudo mv /tmp/prod.properties /var/lib/jenkins/credentials/ &&
                        sudo chown -R jenkins:jenkins /var/lib/jenkins/credentials && sudo chmod 600 /var/lib/jenkins/credentials/prod.properties'
   ```
2. Edit it on the server and replace every `CHANGE_ME` (GitHub token, Grafana login, SMTP account, Razorpay keys, the admin password).
   Leave `GENERATE` where it is: those are secrets only Jenkins and the services need, and the script makes strong random values.
   A backslash in a value is written `\\`.
3. Run the script, either
   - **in the Script Console** (Manage Jenkins > Script Console): paste the script, change `PROPS_FILE` to
     `/var/lib/jenkins/credentials/prod.properties`, Run; or
   - **from your machine** with an API token of an admin user (User > Configure > API Token):
     ```
     sed "s#__PROPS_FILE__#/var/lib/jenkins/credentials/prod.properties#" load-jenkins-credentials.groovy |
       curl -s -u <user>:<api-token> --data-urlencode "script@-" https://<jenkins>/scriptText
     ```
4. Read the output: `created`, `updated`, `kept` and, at the end, the ids that were **skipped** because they still hold `CHANGE_ME`.
5. Delete the file: `sudo shred -u /var/lib/jenkins/credentials/prod.properties`.

## Behaviour to know

- Secret values are never printed or logged by the script.
- It is safe to run again. An id that already exists is updated with the new value, **except** when the value is `GENERATE`: an existing
  credential is never replaced by a generated one (the Postgres password, for example, is already stored inside the database volume, and
  the registry login inside the running registry).
- Entries still holding `CHANGE_ME` or an empty value are skipped, so a half-filled file overwrites nothing.
- Generated values exist only inside Jenkins. If you ever need one, read it in the Script Console with
  `com.cloudbees.plugins.credentials.SystemCredentialsProvider.instance.credentials.find { it.id == '<id>' }.secret.plainText`.
- The credentials are created in the **global** domain with global scope, which is what `credentials('<id>')` in the jobs looks up.
- Requires the Credentials, Credentials Binding and Plain Credentials plugins (see `../JENKINS_PLUGINS.md`).
- `*.properties` in this folder is git-ignored; only the `.example` templates are tracked. Do not put real values into the examples.
