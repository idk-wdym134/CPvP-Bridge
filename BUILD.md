# Alpha 1 build

This is a transitional experimental package for Minecraft 1.19.2, Quilt and Java 17.
It compiles the new bootstrap and combines the original project-owned Amarite and
Invictus bridge bytecode. The original third-party dependency mods are not included.

## Local build

Requirements: JDK 17 (or a newer JDK supporting --release 17) and Python 3.

Run from the repository root:

```sh
python3 tools/build.py
```

Output: build/libs/CPvP-Bridge-0.1.0-alpha.1.jar.

The script verifies the SHA-256 hashes of the two original bridge JARs,
checks Java 17 class-file versions, and excludes compile-only API signatures
from the resulting JAR. The original bridge implementation source is not yet
reconstructed; this is not a full from-source build.

## Testing

Remove the two standalone legacy CPvP bridge JARs before installing the unified
JAR. Use the existing Alpha 6 datapack and compatible third-party dependencies.
Test in a backed-up private training world. A successful CI build is a static
packaging check, not proof of in-game compatibility. LiveBridge and additional
Enchancement/Elysium-specific integrations are not implemented in this alpha.
