#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
# Copyright (c) 2026 UniRedeem contributors
"""Package exact committed project source plus the bundled libraries' source JARs."""
import argparse
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import subprocess
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--output-dir", type=Path, default=ROOT / ".release-staging")
args = parser.parse_args()
version = ET.parse(ROOT / "pom.xml").getroot().findtext("{http://maven.apache.org/POM/4.0.0}version")
commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
project = subprocess.check_output(["git", "archive", "--format=zip", commit], cwd=ROOT)
prefix = f"uniredeem-{version}/"
cache = ROOT / ".release-staging" / "third-party-sources"
cache.mkdir(parents=True, exist_ok=True)
args.output_dir.mkdir(parents=True, exist_ok=True)
output = args.output_dir / f"uniredeem-{version}-source.zip"
checksums = {}
with zipfile.ZipFile(io.BytesIO(project)) as source, zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
    dependencies = json.loads(source.read("licenses/dependencies.json"))
    for item in source.infolist():
        path = PurePosixPath(item.filename)
        if path.is_absolute() or ".." in path.parts:
            raise ValueError("Unsafe source archive path")
        if not item.is_dir():
            archive.writestr(prefix + item.filename, source.read(item))
    for dependency in dependencies:
        name = dependency["source_file"]
        url = dependency["source_url"]
        if Path(name).name != name or not url.startswith("https://repo.maven.apache.org/maven2/"):
            raise ValueError("Unexpected dependency source location")
        local = cache / name
        if not local.exists():
            request = urllib.request.Request(url, headers={"User-Agent": "UniRedeem-source-packager/2"})
            with urllib.request.urlopen(request, timeout=60) as response:
                data = response.read(64 * 1024 * 1024 + 1)
            if len(data) > 64 * 1024 * 1024:
                raise ValueError("Source archive exceeds size limit")
            local.write_bytes(data)
        if not zipfile.is_zipfile(local):
            raise ValueError(f"Invalid source JAR: {name}")
        data = local.read_bytes()
        checksums[name] = hashlib.sha512(data).hexdigest()
        if checksums[name] != dependency["source_sha512"]:
            raise ValueError(f"Source checksum mismatch: {name}")
        archive.writestr(prefix + "third-party-sources/" + name, data)
    archive.writestr(prefix + "SOURCE-MANIFEST.json", json.dumps({"commit": commit, "version": version, "dependency_source_sha512": checksums}, indent=2) + "\n")
output.with_suffix(output.suffix + ".sha512").write_text(hashlib.sha512(output.read_bytes()).hexdigest() + "  " + output.name + "\n", encoding="ascii")
print(f"Corresponding source packaged: {output.name} ({commit[:7]})")
