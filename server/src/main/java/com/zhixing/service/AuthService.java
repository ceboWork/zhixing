package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.common.BizException;
import com.zhixing.config.AppProperties;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.ScheduleTemplate;
import com.zhixing.entity.User;
import com.zhixing.mapper.UserMapper;
import com.zhixing.security.JwtService;
import com.zhixing.security.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final JwtService jwtService;
    private final SettingService settingService;
    private final AppProperties props;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public Vo.Auth register(Req.Register req) {
        if (!props.isOpenRegister()) {
            throw new BizException(403, "已关闭注册，请联系管理员开通账号");
        }
        String username = requireText(req.getUsername(), "用户名不能为空");
        String password = requireText(req.getPassword(), "密码不能为空");
        if (username.length() < 3 || username.length() > 32) {
            throw new BizException("用户名长度需在 3~32 之间");
        }
        if (password.length() < 6) {
            throw new BizException("密码至少 6 位");
        }
        if (findByUsername(username) != null) {
            throw new BizException(409, "用户名已被占用");
        }
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setNickname(blank(req.getNickname()) ? username : req.getNickname().trim());
        user.setRole("USER");
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        userMapper.insert(user);

        ScheduleTemplate template = settingService.defaultTemplate();
        if (template != null) {
            settingService.applyTemplate(user.getId(), template);
        }
        log.info("user registered: id={} username={}", user.getId(), username);
        return issue(user);
    }

    public Vo.Auth login(Req.Login req) {
        User user = findByUsername(requireText(req.getUsername(), "请输入用户名"));
        if (user == null || !encoder.matches(req.getPassword() == null ? "" : req.getPassword(),
                user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码不正确");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException(403, "账号已停用，请联系管理员");
        }
        return issue(user);
    }

    public Vo.Auth me() {
        User user = userMapper.selectById(UserContext.requireUserId());
        if (user == null) {
            throw new BizException(401, "账号不存在");
        }
        Vo.Auth vo = new Vo.Auth();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setRole(user.getRole());
        return vo;
    }

    public void changePassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(401, "账号不存在");
        }
        if (!encoder.matches(oldPassword == null ? "" : oldPassword, user.getPasswordHash())) {
            throw new BizException("原密码不正确");
        }
        if (blank(newPassword) || newPassword.trim().length() < 6) {
            throw new BizException("新密码至少 6 位");
        }
        if (newPassword.trim().equals(props.getAdmin().getInitPassword())) {
            throw new BizException("不能继续使用初始密码");
        }
        user.setPasswordHash(encoder.encode(newPassword.trim()));
        userMapper.updateById(user);
    }

    public String encode(String raw) {
        return encoder.encode(raw);
    }

    public void resetPassword(Long userId, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if (blank(newPassword) || newPassword.trim().length() < 6) {
            throw new BizException("新密码至少 6 位");
        }
        user.setPasswordHash(encoder.encode(newPassword.trim()));
        userMapper.updateById(user);
    }

    private Vo.Auth issue(User user) {
        Vo.Auth vo = new Vo.Auth();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setRole(user.getRole());
        vo.setToken(jwtService.create(user.getId(), user.getUsername(), user.getRole()));
        return vo;
    }

    private User findByUsername(String username) {
        return userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username.trim()));
    }

    private String requireText(String value, String message) {
        if (blank(value)) {
            throw new BizException(message);
        }
        return value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
