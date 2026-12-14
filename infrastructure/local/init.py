#!/usr/bin/env python3
"""Generate credentials for the isolated local object store."""

import json
import os
from pathlib import Path
import secrets


directory = Path(__file__).resolve().parent / ".local"
config_path = directory / "config.json"
env_path = directory / "backend.env"

if config_path.exists() or env_path.exists():
    if not (config_path.is_file() and env_path.is_file()):
        raise SystemExit("Local configuration is incomplete; inspect .local before regenerating it.")
    print("Local configuration already exists; keeping existing credentials.")
    raise SystemExit(0)

directory.mkdir(mode=0o700, parents=True, exist_ok=True)
reader_access, reader_secret, writer_access, writer_secret = (
    secrets.token_hex(24) for _ in range(4)
)
config = {
    "identities": [
        {
            "name": "image-reader",
            "credentials": [{"accessKey": reader_access, "secretKey": reader_secret}],
            "actions": ["Read:quickbite-images"],
        },
        {
            "name": "sample-image-writer",
            "credentials": [{"accessKey": writer_access, "secretKey": writer_secret}],
            "actions": ["Write:quickbite-images/sample-food/*", "Write:quickbite-images/sample-logos/*"],
        },
    ]
}
environment = {
    "SERVER_ADDRESS": "127.0.0.1",
    "SPRING_DATASOURCE_URL": "jdbc:h2:mem:quickbite;DB_CLOSE_DELAY=-1",
    "SPRING_DATASOURCE_USERNAME": "sa",
    "SPRING_DATASOURCE_PASSWORD": "",
    "QUICKBITE_SECURITY_ISSUER_URI": "https://quickbite-uaa.talaatharb.net/realms/quickbite",
    "QUICKBITE_STORAGE_ENDPOINT": "http://127.0.0.1:18333",
    "QUICKBITE_STORAGE_BUCKET": "quickbite-images",
    "QUICKBITE_STORAGE_ACCESS_KEY": reader_access,
    "QUICKBITE_STORAGE_SECRET_KEY": reader_secret,
    "QUICKBITE_STORAGE_SAMPLE_ACCESS_KEY": writer_access,
    "QUICKBITE_STORAGE_SAMPLE_SECRET_KEY": writer_secret,
    "QUICKBITE_POPULATE_TEST_DATA": "true",
}

for path, content in (
    (config_path, json.dumps(config, indent=2) + "\n"),
    (env_path, "".join(f"export {key}='{value}'\n" for key, value in environment.items())),
):
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as file:
        file.write(content)

print("Created local object-store configuration and backend environment.")
