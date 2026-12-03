// Creates or updates the Jenkins credentials the jobs need, from a properties file that lives only on the Jenkins server.
//
// Run it in Manage Jenkins > Script Console (set PROPS_FILE below first), or from a shell: see README.md in this folder.
// The script is safe to run again: an existing credential with the same id is updated, others are created. Secret values are never
// printed. A value of GENERATE makes the script create a strong random value (only for secrets nobody has to type anywhere else); an
// existing credential is never replaced by a generated value, so running the script again cannot break a deployed database or registry.
//
// File format (java .properties; escape a backslash in a value as \\):
//   <id>.secret=...                 -> "Secret text" credential
//   <id>.username=... + <id>.password=...   -> "Username with password" credential
//   <id>.description=...            -> optional
// Entries whose value is empty or still contains CHANGE_ME are skipped (and listed), so a half-filled file never overwrites anything.

import com.cloudbees.plugins.credentials.CredentialsScope
import com.cloudbees.plugins.credentials.SystemCredentialsProvider
import com.cloudbees.plugins.credentials.common.IdCredentials
import com.cloudbees.plugins.credentials.domains.Domain
import com.cloudbees.plugins.credentials.impl.UsernamePasswordCredentialsImpl
import hudson.util.Secret
import org.jenkinsci.plugins.plaincredentials.impl.StringCredentialsImpl

import java.security.SecureRandom

final String PROPS_FILE = '__PROPS_FILE__'   // the README replaces this; or type the path, for example /var/lib/jenkins/credentials/prod.properties

final String ALPHABET = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'
final SecureRandom random = new SecureRandom()

def generate = { int length ->
    StringBuilder sb = new StringBuilder()
    length.times { sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length()))) }
    sb.toString()
}
def usable = { String v -> v != null && v.trim() && !v.contains('CHANGE_ME') }

File file = new File(PROPS_FILE)
if (!file.isFile()) {
    println "ERROR: the properties file '${PROPS_FILE}' does not exist on the Jenkins server."
    return
}
Properties props = new Properties()
file.withInputStream { props.load(it) }

def provider = SystemCredentialsProvider.getInstance()
def store = provider.getStore()
def existing = [:]
store.getCredentials(Domain.global()).each { c -> if (c instanceof IdCredentials) existing[c.id] = c }

Set<String> ids = props.stringPropertyNames().collect { it.substring(0, it.lastIndexOf('.')) } as Set
int created = 0, updated = 0
List<String> skipped = []

ids.sort().each { String id ->
    String description = props.getProperty("${id}.description") ?: "Created by load-jenkins-credentials.groovy"
    def made = null
    boolean wantsGenerated = props.getProperty("${id}.secret")?.trim() == 'GENERATE' || props.getProperty("${id}.password")?.trim() == 'GENERATE'
    if (wantsGenerated && existing[id] != null) {
        // A generated value must never replace one that is already in use (a database password, for example, is baked into its volume).
        println "kept     ${id} (already exists; GENERATE never overwrites)"
        return
    }
    if (props.containsKey("${id}.secret")) {
        String value = props.getProperty("${id}.secret")
        if (value?.trim() == 'GENERATE') value = generate(48)
        if (!usable(value)) { skipped << id; return }
        made = new StringCredentialsImpl(CredentialsScope.GLOBAL, id, description, Secret.fromString(value))
    } else if (props.containsKey("${id}.password")) {
        String user = props.getProperty("${id}.username")
        String password = props.getProperty("${id}.password")
        if (password?.trim() == 'GENERATE') password = generate(32)
        if (!usable(user) || !usable(password)) { skipped << id; return }
        made = new UsernamePasswordCredentialsImpl(CredentialsScope.GLOBAL, id, description, user, password)
    } else {
        return   // only a .description or .username line: nothing to create
    }
    def old = existing[id]
    if (old != null) {
        store.updateCredentials(Domain.global(), old, made)
        updated++
        println "updated  ${id}"
    } else {
        store.addCredentials(Domain.global(), made)
        created++
        println "created  ${id}"
    }
}
provider.save()
println "\nDone: ${created} created, ${updated} updated, ${skipped.size()} skipped."
if (skipped) println "Skipped (empty or CHANGE_ME): ${skipped.join(', ')}"
