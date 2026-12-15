package com.knmusic321.mcserverfinder.core;

/** Danh sách server Minecraft Java công cộng nổi tiếng để dò tìm tự động khi không cần nhập IP. */
public final class PopularServers {

    /** Các địa chỉ server công cộng phổ biến (có thể thay đổi theo thời gian; ứng dụng chỉ kiểm tra trạng thái công khai). */
    public static final String[] HOSTS = new String[] {
            "mc.hypixel.net",
            "play.cubecraft.net",
            "play.pika-network.net",
            "mc.gamster.org",
            "play.vimeworld.com",
            "play.originrealms.com",
            "play.manacube.com",
            "play.wynncraft.com",
            "play.2b2t.org",
            "mc.blocksmc.com",
            "play.mccentral.org",
            "play.jartexnetwork.com",
            "play.skycade.net",
            "play.purpleprison.net",
            "mc.loyisa.cn",
            "play.venitymc.com"
    };

    private PopularServers() {
    }

    public static int count() {
        return HOSTS.length;
    }

    /** Có phải một mục hợp lệ (host hoặc host:port) hay không. */
    public static boolean isValidEntry(String entry) {
        return HostPort.parse(entry) != null;
    }
}
