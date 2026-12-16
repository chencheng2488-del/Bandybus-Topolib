# BandyBus's Topolib

**Mod ID:** `bandybus_topolib`

BandyBus's Topolib is a node-topology library for Minecraft: Java Edition mods. It does not add standalone content or gameplay; instead, it provides shared infrastructure for nodes, links, networks and resource transfer. Mods use it to declare which blocks act as nodes, how nodes may connect, and how resources move through the resulting network.

## Full Introduction

BandyBus's Topolib is a node-topology library for Minecraft: Java Edition mod developers. It is designed for tech, magic and logistics mods that need a reusable network layer rather than implementing node tracking, link validation, connectivity updates and resource settlement from scratch.

The library separates the graph model, public API and runtime engine from Minecraft itself. Loader-specific adapters connect the engine to Forge, Fabric and NeoForge, while the core remains independent of Minecraft classes.

Current version: **0.2.0-beta.3**. The public API is frozen within the 0.2.0 series while the project remains in beta. Topolib targets Minecraft: Java Edition only and does not support Bedrock Edition.

## Design Goals

- Keep `graph`, `api` and `core` independent of Minecraft;
- Keep network authority on the server: link validation, filtering, permissions and settlement;
- Protect existing save data when a topology save is corrupt or only partially loaded;
- Make network state observable through commands, GUIs and diagnostics;
- Reuse one engine across multiple Minecraft versions through loader adapters.

## Features

- Node, link, network and connectivity management;
- Per-node buffered resource settlement with actual-extraction conservation;
- Transfer rate, range, offset, enabled state and network capacity settings;
- Allow/deny filters for node types, resources, dimensions and owners;
- Server-side ownership checks: unowned nodes are public, owned nodes require the owner or an operator;
- Linker item, node GUI and `/topolib` diagnostic commands;
- Corrupt-save protection: failed loads disable automatic saving;
- Event-driven node discovery on chunk load, block placement and block removal where supported.

## Modules

### Graph

The pure graph layer: nodes, edges, adjacency, connected components and related operations. It contains no Minecraft types.

### API

The public contract layer:

- `NodeType`, `NodePos`, `TypeId`
- `ResourceKey`, `ResourceStorage`
- `NodeSettings`
- `NodeFilterSpec`
- `LinkRule`
- topology events

### Core

The runtime engine:

- registration and unregistration;
- link creation and removal;
- scanning and automatic edge maintenance;
- network membership and connectivity;
- buffered settlement;
- extraction conservation and `TransferReport`;
- persistence through `DataStore` / `DataView`.

### Minecraft Adapters

`topolib-mc-*` provides Minecraft value conversion, save storage and server world access. Loader modules add:

- Forge / NeoForge: registration, event buses, networking, menus and screens;
- Fabric: Fabric API events, networking and client screens;
- block/block-entity binding to `TypeId`;
- linker item, discovery, commands and self-test entry points.

## Quick Start

The examples below use a Forge/NeoForge adapter with `NodeRegistration`; class names and registration entry points differ between loader/version adapters. See the matching `USAGE.md` for the exact version.

### Node Registration and Block Binding

Registering a `NodeType` only declares that the type exists. To make a block participate in the topology, it must also be bound to that type:

```java
public static final TypeId JAR = TypeId.of("mymod", "mana_jar");
public static final TypeId CABLE = TypeId.of("mymod", "mana_cable");
public static final ResourceKey MANA = ResourceKey.of("mymod", "mana");

NodeRegistration.of(JAR)
        .resource(MANA)
        .linkRule(LinkRule.inbound(CABLE))
        .bindBlockEntity(ManaJarTile.class)
        .register();

NodeRegistration.of(CABLE)
        .linkRule(LinkRule.both(CABLE))
        .linkRule(LinkRule.inbound(JAR))
        .bindBlockEntity(ManaCableTile.class)
        .register();
```

Supported binding styles:

- `bindBlockEntity(Class)` — match a block-entity class;
- `bindBlock(Block)` — match a normal block without a block entity;
- `bindResolver(...)` — custom matching by interface, registry name or contents.

Once bound, the discovery layer maintains nodes as chunks load and blocks are placed or removed. The block does not need to extend any Topolib class. When binding blocks from optional mods, guard the integration so missing classes are never loaded.

A position normally resolves to one node type. If several bindings match the same block, resolver order decides; there is no automatic conflict arbitration. Forge 1.7.10 currently supports only manual `topology.register` and does not yet have the discovery/binding layer.

### Resource Storage

Implement `ResourceStorage` for the container that a node exposes:

```java
public final class ManaJarStorage implements ResourceStorage {
    private final ManaJarTile tile;

    @Override public ResourceKey key() { return MANA; }
    @Override public long amount() { return tile.getMana(); }
    @Override public long capacity() { return tile.getCapacity(); }
    @Override public long space() { return capacity() - amount(); }

    @Override
    public long insert(long requested, boolean simulate) {
        long accepted = Math.min(requested, space());
        if (!simulate) tile.setMana(tile.getMana() + accepted);
        return accepted;
    }

    @Override
    public long extract(long requested, boolean simulate) {
        long taken = Math.min(requested, amount());
        if (!simulate) tile.setMana(tile.getMana() - taken);
        return taken;
    }

    @Override public boolean valid() { return true; }
    @Override public boolean creative() { return false; }
    @Override public LocalizedText label() { return LocalizedText.literal("Mana Jar"); }
}
```

Register the resolver that maps a world position to this storage:

```java
TopolibApi.addStorageResolver((level, pos) ->
        level.getBlockEntity(pos) instanceof ManaJarTile tile
                ? new ManaJarStorage(tile) : null);
```

### Connect and Settle

```java
Topology topology = TopolibServer.topology(server);

NodePos jar = TopolibServer.posOf(level, jarPos);
NodePos cable = TopolibServer.posOf(level, cablePos);

topology.register(jar, TopolibApi.nodeTypes().require(JAR), player.getUUID());
topology.register(cable, TopolibApi.nodeTypes().require(CABLE), player.getUUID());

topology.connect(cable, jar);

TransferReport report = topology.settle();
long moved = report.moved();
long lost = report.lost();
```

Whether a link is allowed is decided by combining both sides' `LinkRule`. Resource-key mismatches, disallowed pairs and strong-source conflicts return a specific `ConnectResult`.

### Commands and UI

- `/topolib status` — node and network counts;
- `/topolib test` — create test nodes at the player's position;
- Node screen — type, network, buffer, link count and filter settings;
- Linker item — right-click node A, then node B, to connect or disconnect.

## Supported Versions

The project plans to cover Minecraft 1.6.4 through 26.3. Current completion:

| Minecraft: Java Edition | Forge | Fabric | NeoForge |
|---|---|---|---|
| 1.7.10 | 🟡 Server-only | — | — |
| 1.12.2 | ✅ | — | — |
| 1.16.5 | ✅ | ⬜ | — |
| 1.18.2 | ✅ | ✅ | — |
| 1.19.2 | ✅ | ✅ | — |
| 1.20.1 | ✅ | ✅ | ⬜ |
| 1.21.1 | ⬜ | ✅ | ✅ |
| 1.6.4 | ⬜ Legacy toolchain pending | — | — |

- ✅ build, server self-test and at least one real client/network verification passed;
- 🟡 server-side line only; presentation layer not migrated;
- ⬜ not completed.

## Environment

- Forge 1.7.10 / 1.12.2 / 1.16.5: Java 8
- Forge 1.18.2 / 1.19.2 / 1.20.1: Java 17
- Fabric 1.18.2 / 1.19.2 / 1.20.1: Java 17
- Fabric 1.21.1: Java 21
- NeoForge 1.21.1: Java 21

## Installation

Topolib is currently distributed primarily as GitHub Release adapter jars. A stable Maven coordinate is not yet published.

Place the adapter jar for the target Minecraft version in the instance's `mods` folder, or include it from `libs/` while developing a dependent mod. Loader and Minecraft versions must match the adapter.

## License

Apache License 2.0.

## Links

- Repository: https://github.com/chencheng2488-del/Bandybus-Topolib
- Releases: https://github.com/chencheng2488-del/Bandybus-Topolib/releases
- Version matrix: `VERSION_MATRIX.md`
- Integration guide: `USAGE.md` / `API.md` / `EVENTS.md`
