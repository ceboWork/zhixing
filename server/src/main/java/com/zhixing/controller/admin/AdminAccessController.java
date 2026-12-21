package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Vo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/** 管理端：用户端访问地址 */
@RestController
@RequestMapping("/api/admin/access")
public class AdminAccessController {

    @Value("${server.port:8080}")
    private int serverPort;

    @GetMapping("/info")
    public R<Vo.AccessInfo> info() {
        Vo.AccessInfo info = new Vo.AccessInfo();
        info.setLanIps(siteLocalIpv4s());
        info.setServerPort(serverPort);
        info.setHostName(safeHostName());
        return R.ok(info);
    }

    /** 本机局域网 IPv4，排除回环与虚拟网卡 */
    private List<String> siteLocalIpv4s() {
        List<String> result = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nic : Collections.list(nics)) {
                String name = nic.getName() == null ? "" : nic.getName().toLowerCase();
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()
                        || name.startsWith("utun") || name.startsWith("bridge") || name.startsWith("awdl")
                        || name.startsWith("llw") || name.startsWith("an")) {
                    continue;
                }
                for (InetAddress addr : Collections.list(nic.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress() && addr.isSiteLocalAddress()) {
                        result.add(addr.getHostAddress());
                    }
                }
            }
        } catch (Exception e) {
            return result;
        }
        return result;
    }

    private String safeHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "";
        }
    }
}
