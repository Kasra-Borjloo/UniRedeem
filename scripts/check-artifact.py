"""Check the assembled distributable, including stale-class and JDBC service regressions."""
from collections import Counter
from pathlib import Path
import json
import sys
import zipfile

jar = Path(sys.argv[1] if len(sys.argv) > 1 else "uniredeem-universal/target/uniredeem-universal-2.0.0.jar")
with zipfile.ZipFile(jar) as archive:
    names = archive.namelist()
    assert not [name for name, count in Counter(names).items() if count > 1], "Duplicate ZIP entries"
    for resource in ("plugin.yml", "bungee.yml", "velocity-plugin.json", "config.yml", "messages.yml"):
        assert resource in names, resource
    assert "version: 2.0.0" in archive.read("plugin.yml").decode()
    assert json.loads(archive.read("velocity-plugin.json"))["version"] == "2.0.0"
    assert "folia-supported: true" in archive.read("plugin.yml").decode()
    for platform, main in (("bukkit", "Bukkit"), ("bungee", "Bungee"), ("velocity", "Velocity")):
        assert f"com/uniredeem/{platform}/{main}UniRedeem.class" in names
    for notice in ("LICENSE", "NOTICE", "THIRD_PARTY_NOTICES.md", "licenses/dependencies.json", "licenses/mysql-connector-j-LICENSE"):
        assert "META-INF/uniredeem/" + notice in names, f"Missing legal notice: {notice}"
    assert b"GNU GENERAL PUBLIC LICENSE" in archive.read("META-INF/uniredeem/LICENSE")
    actions = archive.read("com/uniredeem/common/command/AdminActions.class")
    assert b"describe" in actions and b"campaign" in actions, "Stale shaded classes"
    assert "com/google/gson/Gson.class" not in names, "Gson must be relocated"
    assert "com/zaxxer/hikari/HikariDataSource.class" not in names, "Hikari must be relocated"
    drivers = archive.read("META-INF/services/java.sql.Driver").decode()
    assert "org.sqlite.JDBC" in drivers and "com.mysql.cj.jdbc.Driver" in drivers
print(f"Verified universal JAR: {jar.name}")
