package com.sgsreplica.core.extslot;

import java.nio.file.Paths;
import java.util.List;

/** M27 本地验收 CLI：扩展清单差异比对与默认联机地址输出。 */
public final class M27Cli {
    private M27Cli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: M27Cli diff <localJson> <remoteJson> | online-default | ensure <nonameDir>");
            System.exit(2);
        }
        switch (args[0]) {
            case "diff":
                List<ExtensionCompat.Item> local = ExtensionCompat.parseRoster(args[1]);
                List<ExtensionCompat.Item> remote = ExtensionCompat.parseRoster(args[2]);
                System.out.println(ExtensionCompat.diff(local, remote).toJson());
                break;
            case "online-default":
                System.out.println(PresetConfig.DEFAULT_ONLINE_SERVER);
                break;
            case "ensure":
                PresetConfig.ensureOnlineDefaults(Paths.get(args[1]));
                System.out.println(PresetConfig.readOnlineServer(Paths.get(args[1])));
                break;
            default:
                throw new IllegalArgumentException("unknown command: " + args[0]);
        }
    }
}
