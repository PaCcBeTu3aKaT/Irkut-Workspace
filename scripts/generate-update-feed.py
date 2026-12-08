from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
import re
import sys
import xml.etree.ElementTree as ET


def metadata(archive, version, repository):
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError("Invalid version")
    if not re.fullmatch(r"[\w.-]+/[\w.-]+", repository):
        raise ValueError("Invalid repository")
    descriptors = []
    with ZipFile(archive) as package:
        for name in package.namelist():
            if "/lib/" not in name or not name.endswith(".jar"):
                continue
            with ZipFile(BytesIO(package.read(name))) as jar:
                if "META-INF/plugin.xml" in jar.namelist():
                    descriptor = ET.fromstring(jar.read("META-INF/plugin.xml"))
                    if descriptor.findtext("id") == "org.irkut.idea":
                        descriptors.append(descriptor)
    if len(descriptors) != 1:
        raise ValueError("Expected one Irkut plugin descriptor")
    descriptor = descriptors[0]
    if descriptor.findtext("version") != version:
        raise ValueError("Packaged version does not match release version")
    compatibility = descriptor.find("idea-version")
    if compatibility is None or not compatibility.get("since-build"):
        raise ValueError("Missing IDE compatibility")
    root = ET.Element("plugins")
    plugin = ET.SubElement(root, "plugin", id="org.irkut.idea", version=version,
                           url=f"https://github.com/{repository}/releases/download/v{version}/irkut-workspace-{version}.zip")
    ET.SubElement(plugin, "idea-version", compatibility.attrib)
    ET.indent(root)
    return ET.tostring(root, encoding="utf-8", xml_declaration=True)


if __name__ == "__main__":
    archive, version, repository, output = sys.argv[1:]
    Path(output).write_bytes(metadata(archive, version, repository))
