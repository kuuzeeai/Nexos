import os, sys, json, requests
import google.auth.transport.requests
from google.oauth2 import service_account
try:
    info = json.loads(os.environ["FCM_KEY"])
    cred = service_account.Credentials.from_service_account_info(info, scopes=["https://www.googleapis.com/auth/firebase.messaging"])
    cred.refresh(google.auth.transport.requests.Request())
    tipo, pct = sys.argv[1], sys.argv[2]
    msg = (os.environ.get("MSG") or "").splitlines()
    body = {"message": {"topic": "actions", "android": {"priority": "HIGH", "ttl": "300s"}, "data": {
        "tipo": tipo, "pct": pct, "repo": os.environ["GITHUB_REPOSITORY"],
        "run": os.environ["GITHUB_RUN_ID"], "titulo": msg[0] if msg else "ejecución"}}}
    r = requests.post("https://fcm.googleapis.com/v1/projects/%s/messages:send" % info["project_id"],
        headers={"Authorization": "Bearer " + cred.token}, json=body, timeout=15)
    print(r.status_code)
except Exception as e:
    print("notificar:", type(e).__name__)
