"""Google Drive API calls used to provision and publish Testament releases."""

import json
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen
from uuid import uuid4


DRIVE_API = "https://www.googleapis.com/drive/v3"
TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
APK_MEDIA_TYPE = "application/vnd.android.package-archive"


class ReleaseApiError(RuntimeError):
    def __init__(self, method, address, status):
        super().__init__(f"{method} {urlsplit(address).path} returned HTTP {status}")
        self.status = status


def request_json(address, *, method="GET", headers=None, data=None):
    try:
        with urlopen(Request(address, data=data, headers=headers or {}, method=method), timeout=90) as response:
            return json.load(response)
    except HTTPError as exception:
        raise ReleaseApiError(method, address, exception.code) from None


def exchange_token(**parameters):
    return request_json(TOKEN_ENDPOINT, method="POST",
                        headers={"Content-Type": "application/x-www-form-urlencoded"},
                        data=urlencode(parameters).encode())


def access_token(credentials):
    return exchange_token(
        grant_type="refresh_token",
        client_id=credentials["client_id"],
        client_secret=credentials["client_secret"],
        refresh_token=credentials["refresh_token"],
    )["access_token"]


def drive_request(token, path, *, parameters=None, metadata=None):
    address = f"{DRIVE_API}/{path}"
    if parameters:
        address += "?" + urlencode(parameters)
    headers = {"Authorization": f"Bearer {token}"}
    if metadata is None:
        return request_json(address, headers=headers)
    headers["Content-Type"] = "application/json"
    return request_json(address, method="POST", headers=headers, data=json.dumps(metadata).encode())


def list_files(token, query, fields):
    parameters = {"q": query, "fields": f"nextPageToken,files({fields})"}
    while True:
        result = drive_request(token, "files", parameters=parameters)
        yield from result["files"]
        page_token = result.get("nextPageToken")
        if not page_token:
            return
        parameters["pageToken"] = page_token


def release_folder(token):
    query = "trashed = false and mimeType = 'application/vnd.google-apps.folder' and " \
            "appProperties has { key='testament' and value='production-releases' }"
    folders = list(list_files(token, query, "id,webViewLink"))
    if len(folders) > 1:
        raise RuntimeError("Resolve duplicate Testament release folders before continuing.")
    if folders:
        return folders[0]
    return drive_request(token, "files", parameters={"fields": "id,webViewLink"}, metadata={
        "name": "Testament Releases",
        "mimeType": "application/vnd.google-apps.folder",
        "appProperties": {"testament": "production-releases"},
    })


def publicly_downloadable_folder(token, folder_identifier):
    path = f"files/{folder_identifier}/permissions"
    permissions = drive_request(token, path, parameters={"fields": "permissions(type,role,allowFileDiscovery)"})
    public = [permission for permission in permissions.get("permissions", []) if permission["type"] == "anyone"]
    if any(permission["role"] != "reader" or permission.get("allowFileDiscovery", False) for permission in public):
        raise RuntimeError("Set the Testament folder to Anyone with the link as Viewer before publishing.")
    return bool(public)


def share_release_folder(token, folder_identifier):
    if publicly_downloadable_folder(token, folder_identifier):
        return
    drive_request(token, f"files/{folder_identifier}/permissions",
                  metadata={"type": "anyone", "role": "reader", "allowFileDiscovery": False})


def upload_apk(token, apk, metadata):
    boundary = uuid4().hex
    body = (f"--{boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".encode()
            + json.dumps(metadata).encode() + f"\r\n--{boundary}\r\nContent-Type: {APK_MEDIA_TYPE}\r\n\r\n".encode()
            + apk.read_bytes() + f"\r\n--{boundary}--\r\n".encode())
    parameters = urlencode({"uploadType": "multipart", "fields": "id,webViewLink,sha256Checksum,size"})
    return request_json(f"https://www.googleapis.com/upload/drive/v3/files?{parameters}", method="POST", headers={
        "Authorization": f"Bearer {token}",
        "Content-Type": f"multipart/related; boundary={boundary}",
    }, data=body)
