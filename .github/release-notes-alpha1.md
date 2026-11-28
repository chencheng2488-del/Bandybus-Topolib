# Topolib v0.1.0-alpha.1

First tagged build of the library. **Experimental**: the public API may still change in 0.x.

## Highlights

- Strict **per-node buffer + edge** settlement: every node owns its buffer; containers are external endpoints; the network buffer is only used by `WIRELESS_TX` / `WIRELESS_RX`.
- Disabled nodes are removed from connectivity (a closed node cuts the network).
- Networks require a core node (creative > relative source > collector); isolated nodes have no network.
- Leftover node buffers drain to adjacent containers when a component loses its network.
- Optional strong-source uniqueness (`uniqueStrongSource`, default off); distinct results for "second strong source" vs "merging two strong networks".
- Forge 1.20.1 adapter: node discovery, saved data, linker item, generic endpoint GUI, commands, diagnostics.
- First consumer: an Ars Nouveau add-on (source well / beacon / anchor) runs the full node → link → transfer → scan → save → GUI path.

## Test status

357 unit tests green; `verifyCorePurity` passes (core has no Minecraft/loader imports).

## Requirements

- Minecraft 1.20.1, Forge 47.x, Java 17.
- This is a **library**; it adds no content by itself.

## License

Apache License 2.0. See `LICENSE` and `NOTICE`.
