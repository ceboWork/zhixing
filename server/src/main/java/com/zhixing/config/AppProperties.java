package com.zhixing.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "zhixing")
public class AppProperties {

    private String zone = "Asia/Shanghai";
    private boolean openRegister = true;
    private Jwt jwt = new Jwt();
    private Admin admin = new Admin();
    private Seed seed = new Seed();

    @Data
    public static class Seed {
        /** 本地开发用演示账号，线上 profile 需关闭 */
        private boolean demoUser = true;
    }

    @Data
    public static class Jwt {
        private String secret;
        private int expireHours = 168;
    }

    @Data
    public static class Admin {
        private String username = "admin";
        private String initPassword;
        private String nickname = "知行管理员";
    }
}
