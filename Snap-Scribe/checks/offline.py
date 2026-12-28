"""Run with python3 checks/offline.py from the nested project."""
from pathlib import Path
import re
import xml.etree.ElementTree as xml

main = Path("app/src/main")
android = "{http://schemas.android.com/apk/res/android}"
manifest = xml.parse(main / "AndroidManifest.xml")
assert manifest.find("application").get(android + "allowBackup") == "false"
permissions = {item.get(android + "name").split(".")[-1] for item in manifest.findall("uses-permission")}
assert permissions == {"USE_BIOMETRIC", "CAMERA", "READ_MEDIA_IMAGES", "READ_EXTERNAL_STORAGE", "READ_MEDIA_VISUAL_USER_SELECTED"}
rules = xml.parse(main / "res/xml/data_extraction_rules.xml")
for group in (rules.find("cloud-backup"), rules.find("device-transfer"), xml.parse(main / "res/xml/backup_rules.xml").getroot()):
    domains = {item.get("domain") for item in group.findall("exclude") if item.get("path") == "."}
    assert domains >= {"database", "file", "sharedpref", "root", "external", "device_database", "device_sharedpref", "device_file", "device_root"}
print("Backup exclusions and source permissions OK")

code = main / "java/com/genius/snapscribe"
for path in code.rglob("*.kt"):
    assert not re.search(r"Session\.Pro|\bisPro\b|ProRoute|startTrial|BillingCycle|\.subscribe\(", path.read_text()), path
for filename in ("Collections.kt", "Export.kt", "CameraCaptureScreen.kt", "FolderDetailScreen.kt"):
    assert "Session" not in next(code.rglob(filename)).read_text(), filename
for folder in ("values", "values-en"):
    strings = xml.parse(main / "res" / folder / "strings.xml")
    for item in strings.findall("string"):
        assert not re.search(r"\b(pro|trial|subscribe|subscription|upgrade|premium|langganan|berlangganan)\b", item.text or "", re.I), item.attrib
print("No paid routes, feature gates or paid labels found in checked paths")
