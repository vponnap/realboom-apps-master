// Signs in to the API gateway with COV_USER / COV_PASS and prints the access token (nothing else) for the coverage upload.
// Used only by the Coverage Jenkinsfile. The password is read from the environment, never from an argument.
const baseUrl = process.env.BASE_URL;
const body = JSON.stringify({ requestObject: { username: process.env.COV_USER, password: process.env.COV_PASS } });
try {
  const response = await fetch(`${baseUrl}/api/v1/uam/identity/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body,
  });
  const json = await response.json();
  const token = json.responseObject?.token ?? json.responseObject?.accessToken;
  if (!token) {
    console.error(`Sign-in for the upload failed (HTTP ${response.status}).`);
    process.exit(1);
  }
  process.stdout.write(token);
} catch (error) {
  console.error(`Sign-in for the upload failed: ${error.message}`);
  process.exit(1);
}
