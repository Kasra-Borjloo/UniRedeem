# Third-party notices

UniRedeem's own source is licensed under GPL-3.0-only. Bundled libraries retain their own copyright and license terms; this project does not relicense them.

## Bundled runtime components

| Component | Version | License | Upstream |
| --- | --- | --- | --- |
| HikariCP | `4.0.3` | Apache-2.0 | [Upstream](https://github.com/brettwooldridge/HikariCP) |
| SQLite JDBC | `3.54.1.0` | Apache-2.0 AND BSD-2-Clause; SQLite core public domain | [Upstream](https://github.com/xerial/sqlite-jdbc) |
| MySQL Connector/J | `8.4.0` | GPL-2.0-only WITH Universal-FOSS-exception-1.0 | [Upstream](https://github.com/mysql/mysql-connector-j) |
| Gson | `2.15.0` | Apache-2.0 | [Upstream](https://github.com/google/gson) |
| SLF4J API | `2.0.17` | MIT | [Upstream](https://www.slf4j.org) |
| SnakeYAML | `2.7` | Apache-2.0 | [Upstream](https://bitbucket.org/snakeyaml/snakeyaml) |
| Protocol Buffers Java | `3.25.1` | BSD-3-Clause | [Upstream](https://github.com/protocolbuffers/protobuf) |
| Error Prone Annotations | `2.50.0` | Apache-2.0 | [Upstream](https://github.com/google/error-prone) |

License texts and the notices embedded in the distributed upstream JARs are preserved in `licenses/`, and copied into the plugin JAR under `META-INF/uniredeem/`. Apache-licensed components use the included Apache-2.0 text. Source archive contents retain their upstream headers and notices unchanged.

MySQL Connector/J is distributed under GPLv2 with the Universal FOSS Exception 1.0. Its complete upstream licensing manual, including that exception and bundled-component notices, is retained in `licenses/mysql-connector-j-LICENSE`. UniRedeem uses its public JDBC interfaces; the connector remains separately licensed.

SQLite JDBC includes Apache-licensed driver code, Zentus BSD notices and the public-domain SQLite engine. Both license files embedded in its upstream JAR are retained.

HikariCP, Gson and SnakeYAML packages are relocated by Maven Shade to avoid plugin classloader conflicts. This packaging transformation is specified in the POMs; library source is otherwise unmodified.

## Corresponding source

Each release should provide `uniredeem-<version>-source.zip` alongside its binary. That archive includes the exact committed project source, build scripts and the exact source JARs of the bundled libraries above. `licenses/dependencies.json` records their original coordinates and source download locations. `scripts/package-source.py` builds this archive and records source checksums.

## Provided APIs and build tools

Spigot/Bukkit, BungeeCord, Velocity and PlaceholderAPI are compile-time `provided` dependencies; their implementations are not bundled in the plugin. They retain their respective upstream licenses. Maven, the JDK, test libraries and development-only recovery/test tools are not part of the plugin distribution.
