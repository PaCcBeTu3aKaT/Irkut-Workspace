from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
import xml.etree.ElementTree as ET

archives = list(Path("build/distributions").glob("*.zip"))
if len(archives) != 1:
    raise SystemExit(f"Expected one installable ZIP, found {len(archives)}")
with ZipFile(archives[0]) as package:
    names = package.namelist()
    roots = {name.split("/")[0] for name in names if "/" in name}
    if len(roots) != 1 or any("/../" in name or name.startswith("/") for name in names):
        raise SystemExit("Invalid plugin ZIP layout")
    descriptors = []
    for name in names:
        if "/lib/" not in name or not name.endswith(".jar"):
            continue
        with ZipFile(BytesIO(package.read(name))) as jar:
            if "META-INF/plugin.xml" in jar.namelist():
                descriptor = ET.fromstring(jar.read("META-INF/plugin.xml"))
                if descriptor.findtext("id") == "org.irkut.idea":
                    descriptors.append(descriptor)
    if len(descriptors) != 1:
        raise SystemExit("Missing or duplicate Irkut plugin descriptor")
    if not descriptors[0].findtext("version"):
        raise SystemExit("Missing plugin version")
print(f"Verified installable plugin ZIP: {archives[0]}")
