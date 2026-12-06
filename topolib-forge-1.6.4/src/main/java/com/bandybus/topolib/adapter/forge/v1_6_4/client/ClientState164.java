package com.bandybus.topolib.adapter.forge.v1_6_4.client;

/** 客户端最近一次服务端状态快照（1.6.4 GUI 用）。 */
public final class ClientState164 {

    public static int x;
    public static int y;
    public static int z;
    public static String typeId = "";
    public static long networkId = -1L;
    public static long buffer;
    public static long capacity;
    public static int links;
    public static String direction = "BOTH";
    public static final String[] FIELDS = new String[8];

    private ClientState164() {
    }

    public static void accept(int px, int py, int pz, String type, long network,
                              long buf, long cap, int linkCount, String dir, String[] fields) {
        x = px;
        y = py;
        z = pz;
        typeId = type == null ? "" : type;
        networkId = network;
        buffer = buf;
        capacity = cap;
        links = linkCount;
        direction = dir == null ? "BOTH" : dir;
        for (int i = 0; i < FIELDS.length; i++) {
            FIELDS[i] = fields != null && i < fields.length && fields[i] != null
                    ? fields[i] : "";
        }
    }

    public static String field(int index) {
        return FIELDS[index] == null ? "" : FIELDS[index];
    }
}
