# Topolib 1.0.3-fix — NodeDiscovery CME fix

This is a bug-fix release. No API or feature changes.

## Crash

```text
java.util.ConcurrentModificationException
  at com.bandybus.topolib.forge.discovery.NodeDiscovery.onServerTick(NodeDiscovery.java:130)
```

`NodeDiscovery` iterated `DEFERRED` while `register()` could enqueue new positions through
chunk/block callbacks. The server tick loop then crashed.

## Fix

`onServerTick` now snapshots the deferred work before processing:

```text
copy DEFERRED entries -> clear DEFERRED -> register copied positions
```

Unloaded positions are re-queued for the next tick. `register()` may enqueue new work for the
next tick without touching the current iteration.

## Affected adapters

The same deferred-iteration pattern was fixed in:

```text
Forge:    1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
NeoForge: 1.20.1 / 1.20.4 / 1.20.6 / 1.21.1 / 1.21.4 / 1.21.8 / 1.21.11 / 26.1.2 / 26.2 / 26.3
```

The following already used the safe copy pattern or have no deferred discovery and were not
changed:

```text
Forge 1.6.4 / 1.7.10 / 1.12.2 / 1.16.5
Fabric 1.16.5 / 1.18.2 / 1.19.2 / 1.20.1 / 1.21.1
```

## Verification

- Forge 1.20.1 adapter built and loaded in a real 1.20.1 instance.
- `bandybus_topolib (version 0.0NONE -> 1.0.3)` loaded.
- No new `ConcurrentModificationException` after startup/load.

JitPack tag: `v1.0.3-fix`.
