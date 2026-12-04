# Forge 1.21.1 adapter

Status: **server-side only**, 2026-12-04.

Verified against Forge `52.1.21` on an installed dedicated server:

```text
Forge mod loading, version 52.1.21, for MC 1.21.1
Done (6.570s)!
[SELFTEST1211] server_started command_dispatched
```

Implemented:

```text
config
saved data / topology load + save
/topolib command registration
discovery source files copied but not runtime-verified
```

Verified 2026-12-04: real client `/topolib gui` -> OpenGui -> GUI -> Ping (`gui_ping 0 64 0`).

Not implemented / not verified:

```text
GUI
network
linker item
real player discovery
```

This is intentionally not marked complete.