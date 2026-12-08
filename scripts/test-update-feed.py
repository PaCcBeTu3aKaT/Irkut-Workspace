import importlib.util
import io
from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location("feed", Path(__file__).with_name("generate-update-feed.py"))
feed = importlib.util.module_from_spec(spec)
spec.loader.exec_module(feed)


class FeedTest(unittest.TestCase):
    def archive(self, root, version, compatibility='since-build="252" until-build="263.*"'):
        inner = io.BytesIO()
        with ZipFile(inner, "w") as jar:
            jar.writestr("META-INF/plugin.xml", f'<idea-plugin><id>org.irkut.idea</id><version>{version}</version><idea-version {compatibility}/></idea-plugin>')
        archive = Path(root) / "plugin.zip"
        with ZipFile(archive, "w") as package:
            package.writestr("irkut/lib/plugin.jar", inner.getvalue())
        return archive

    def test_feed_matches_packaged_version_and_bounds(self):
        with tempfile.TemporaryDirectory() as root:
            data = feed.metadata(self.archive(root, "1.3.12"), "1.3.12", "owner/repo")
            plugin = ET.fromstring(data).find("plugin")
            self.assertEqual(plugin.get("id"), "org.irkut.idea")
            self.assertEqual(plugin.get("version"), "1.3.12")
            self.assertEqual(plugin.get("url"), "https://github.com/owner/repo/releases/download/v1.3.12/irkut-workspace-1.3.12.zip")
            self.assertEqual(plugin.find("idea-version").attrib, {"since-build": "252", "until-build": "263.*"})

    def test_rejects_mismatch_and_invalid_version(self):
        with tempfile.TemporaryDirectory() as root:
            archive = self.archive(root, "1.3.1")
            with self.assertRaises(ValueError):
                feed.metadata(archive, "1.3.2", "owner/repo")
            with self.assertRaises(ValueError):
                feed.metadata(archive, "1.3.1.1", "owner/repo")


if __name__ == "__main__":
    unittest.main()
