"""Targeted independent-bridge acceptance gate; no device or credentials required."""
from pathlib import Path
import hashlib
import re
import sys
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
main = root / "android/app/src/main"
src = main / "java/com/yegorkapomidorka/headswap"
# SHA-256 of verified V1.0.0-lab baseline files. Do not print file contents.
protected = {
    "Protocol.kt": "00938219f94e354185fdf61d145378d4b75c0d120009e06b3b7782c1f8623e3b",
    "Proto.kt": "4e4bfb7234f1b7cdf6e1c57ebb8bb66833d9958ce594b405c2c69e6697e54120",
    "Handshake.kt": "88ce850bcb1f255d144572d58055b870467ecf1c43706391756f5f755740af46",
    "ProtocolHandshake.kt": "a713fdde14a075ddd65349fe6369f8b5e76acd8e9fae41a34ec6998c6d6964b5",
    "CarLifeSession.kt": "e18ddf53ce93fe94e7e9f9cdefb4e8319225e4cdd8e4c967a593bb1687b5f4db",
    "link/CarTransport.kt": "0d374abbcbfcc51a6e54ad396a9ba70a75f42e6eadc27a3ccec3176eddd2beba",
    "link/StreamTransport.kt": "f35f87a89f91659d45c1b7f745db532496d993fe6b054df3106fdcf5fc220074",
}
errors = []
for relative, expected in protected.items():
    path = src / relative
    if not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
        errors.append("Protected baseline differs: " + relative)
retired_files = (
    "aa/AapSession.kt", "aa/AapTls.kt", "aa/AapFraming.kt", "aa/AapMessages.kt",
    "aa/AaShadowNav.kt", "aa/AaProbe.kt", "aa/AaProjectionDecoder.kt",
    "aa/AaServerCheck.kt", "link/box/BoxConnector.kt", "link/box/BoxHandshake.kt",
    "link/box/BoxFlasher.kt", "link/box/BoxFlashProto.kt", "ui/HuApps.kt",
    "ui/UpgradeNotice.kt", "ui/Upgrade30Notice.kt", "ui/Upgrade40Notice.kt",
)
for relative in retired_files:
    if (src / relative).exists():
        errors.append("Retired production path: " + relative)
# Test fixtures and comments are intentionally outside these checks.
bridge = (src / "aa/BridgeMode.kt").read_text(encoding="utf-8")
if not re.search(r'enum class BridgeMode[^\n]*\{\s*DESKTOP\("desktop"\)\s*;', bridge):
    errors.append("Independent mode contract changed")
manifest = ET.parse(main / "AndroidManifest.xml")
ns = "{http://schemas.android.com/apk/res/android}"
for package in manifest.findall(".//queries/package"):
    if package.get(ns + "name") == "com.google.android.projection.gearhead":
        errors.append("Retired AA package query")
for path in main.rglob("*.kt"):
    text = path.read_text(encoding="utf-8")
    if re.search(r"\bBridgeMode\s*\.\s*ANDROID_AUTO\b", text):
        errors.append("Retired mode reference: " + str(path.relative_to(root)))
if errors:
    print("\n".join(errors), file=sys.stderr)
    sys.exit(1)
print(f"Independent acceptance: {len(protected)} protected baseline files, "
      f"{len(retired_files)} retired production paths absent, single bridge mode verified.")
