package io.vibeboot.core.auth;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpUtil;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.system.entity.SysDept;
import io.vibeboot.core.system.entity.SysUser;
import io.vibeboot.core.system.repository.SysDeptRepository;
import io.vibeboot.core.system.repository.SysUserRepository;
import io.vibeboot.core.system.service.SysLoginLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 在线会话监控与强制下线服务：
 * 基于 Sa-Token tokenSession 记录登录终端元数据（脱敏会话摘要，绝不暴露原始 Token），
 * 支持分页查询在线会话及按单会话/全账号强制踢出并写入安全日志。
 */
@Service
@RequiredArgsConstructor
public class OnlineSessionService {

    private static final String KEY_USER_ID = "vb.userId";
    private static final String KEY_USERNAME = "vb.username";
    private static final String KEY_NICKNAME = "vb.nickname";
    private static final String KEY_DEPT_ID = "vb.deptId";
    private static final String KEY_DEPT_NAME = "vb.deptName";
    private static final String KEY_IP = "vb.ip";
    private static final String KEY_BROWSER = "vb.browser";
    private static final String KEY_OS = "vb.os";
    private static final String KEY_LOGIN_TIME = "vb.loginTime";
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysUserRepository userRepository;
    private final SysDeptRepository deptRepository;
    private final SysLoginLogService loginLogService;

    /**
     * 在当前登录会话的 Sa-Token tokenSession 中绑定用户摘要与终端环境元数据。
     *
     * @param user       已认证用户实体
     * @param clientInfo 客户端请求环境信息
     */
    public void bindCurrentSessionMetadata(SysUser user, ClientRequestInfo clientInfo) {
        SaSession tokenSession = StpUtil.getTokenSession();
        String deptName = null;
        if (user.getDeptId() != null) {
            deptName = deptRepository.findById(user.getDeptId()).map(SysDept::getName).orElse(null);
        }
        tokenSession.set(KEY_USER_ID, user.getId());
        tokenSession.set(KEY_USERNAME, user.getUsername());
        tokenSession.set(KEY_NICKNAME, user.getNickname());
        tokenSession.set(KEY_DEPT_ID, user.getDeptId());
        tokenSession.set(KEY_DEPT_NAME, deptName);
        if (clientInfo != null) {
            tokenSession.set(KEY_IP, clientInfo.ipAddress());
            tokenSession.set(KEY_BROWSER, clientInfo.browser());
            tokenSession.set(KEY_OS, clientInfo.os());
        }
        tokenSession.set(KEY_LOGIN_TIME, LocalDateTime.now().format(DATETIME_FMT));
    }

    /**
     * 分页检索当前活跃的在线登录会话（自动过滤已退出、已过期、被顶替或被强制下线的令牌）。
     *
     * @param page    页码（从 1 开始）
     * @param size    每页条数（上限 100）
     * @param keyword 搜索关键字（匹配用户名、昵称、部门、IP、浏览器、操作系统）
     * @return 脱敏后的在线会话分页结果
     */
    public PageResult<OnlineSessionVO> listOnlineSessions(int page, int size, String keyword) {
        List<String> tokenKeys = StpUtil.searchTokenValue("", 0, -1, false);
        String currentToken = StpUtil.isLogin() ? StpUtil.getTokenValue() : null;
        String kw = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;

        Map<Long, SysUser> userCache = new HashMap<>();
        Map<Long, String> deptNameCache = new HashMap<>();
        List<OnlineSessionVO> sessions = new ArrayList<>();

        for (String key : tokenKeys) {
            String token = extractToken(key);
            if (!StringUtils.hasText(token)) {
                continue;
            }
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null) {
                continue;
            }
            Long userId = parsePositiveLong(loginId);
            if (userId == null) {
                continue;
            }
            long timeoutSeconds = StpUtil.getTokenTimeout(token);
            if (timeoutSeconds == -2) {
                continue;
            }
            SaSession tokenSession = StpUtil.getTokenSessionByToken(token);
            String username = readString(tokenSession, KEY_USERNAME);
            String nickname = readString(tokenSession, KEY_NICKNAME);
            Long deptId = readLong(tokenSession, KEY_DEPT_ID);
            String deptName = readString(tokenSession, KEY_DEPT_NAME);
            String ipAddress = readString(tokenSession, KEY_IP);
            String browser = readString(tokenSession, KEY_BROWSER);
            String os = readString(tokenSession, KEY_OS);

            if (!StringUtils.hasText(username)) {
                SysUser user = userCache.computeIfAbsent(userId, id -> userRepository.findById(id).orElse(null));
                if (user != null) {
                    username = user.getUsername();
                    nickname = user.getNickname();
                    deptId = user.getDeptId();
                }
            }
            if (deptId != null && !StringUtils.hasText(deptName)) {
                deptName = deptNameCache.computeIfAbsent(deptId,
                        id -> deptRepository.findById(id).map(SysDept::getName).orElse(null));
            }

            LocalDateTime loginTime = parseLoginTime(readString(tokenSession, KEY_LOGIN_TIME), tokenSession);
            String sessionId = computeSessionId(token);
            String tokenMasked = maskToken(token);
            boolean isCurrent = token.equals(currentToken);

            OnlineSessionVO vo = new OnlineSessionVO(
                    sessionId,
                    userId,
                    username != null ? username : "-",
                    nickname != null ? nickname : "-",
                    deptId,
                    deptName,
                    ipAddress,
                    browser,
                    os,
                    tokenMasked,
                    loginTime,
                    timeoutSeconds,
                    isCurrent
            );
            if (matchesKeyword(vo, kw)) {
                sessions.add(vo);
            }
        }

        sessions.sort(Comparator
                .comparing(OnlineSessionVO::loginTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(OnlineSessionVO::userId, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(OnlineSessionVO::sessionId));

        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), PageConstants.MAX_PAGE_SIZE);
        long total = sessions.size();
        int fromIndex = Math.min((safePage - 1) * safeSize, sessions.size());
        int toIndex = Math.min(fromIndex + safeSize, sessions.size());
        return new PageResult<>(sessions.subList(fromIndex, toIndex), total, safePage, safeSize);
    }

    /**
     * 根据会话摘要 ID 强制下线单个在线会话，并记录 KICKOUT 安全日志。
     *
     * @param sessionId          会话摘要 ID
     * @param operatorClientInfo 管理员客户端环境信息
     */
    public void kickoutBySessionId(String sessionId, ClientRequestInfo operatorClientInfo) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "会话 ID 不能为空");
        }
        String targetToken = null;
        Object targetLoginId = null;
        List<String> tokenKeys = StpUtil.searchTokenValue("", 0, -1, false);
        for (String key : tokenKeys) {
            String token = extractToken(key);
            if (!StringUtils.hasText(token)) {
                continue;
            }
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null) {
                continue;
            }
            if (computeSessionId(token).equals(sessionId)) {
                targetToken = token;
                targetLoginId = loginId;
                break;
            }
        }
        if (targetToken == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "目标会话不存在或已下线");
        }
        if (StpUtil.isLogin() && targetToken.equals(StpUtil.getTokenValue())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能强制下线当前正在使用的会话");
        }

        Long targetUserId = parsePositiveLong(targetLoginId);
        SaSession tokenSession = StpUtil.getTokenSessionByToken(targetToken);
        String targetUsername = readString(tokenSession, KEY_USERNAME);
        if (!StringUtils.hasText(targetUsername) && targetUserId != null) {
            targetUsername = userRepository.findById(targetUserId).map(SysUser::getUsername).orElse(null);
        }
        String operatorUsername = resolveOperatorUsername();

        StpUtil.kickoutByTokenValue(targetToken);
        loginLogService.record(
                targetUserId,
                targetUsername,
                SysLoginLogService.EVENT_KICKOUT,
                SysLoginLogService.STATUS_SUCCESS,
                operatorClientInfo,
                "已被管理员 " + operatorUsername + " 强制下线"
        );
    }

    /**
     * 强制下线指定用户的全部在线会话，并记录 KICKOUT 安全日志。
     *
     * @param userId             目标用户 ID
     * @param operatorClientInfo 管理员客户端环境信息
     */
    public void kickoutByUserId(Long userId, ClientRequestInfo operatorClientInfo) {
        if (StpUtil.isLogin() && userId.equals(StpUtil.getLoginIdAsLong())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能强制下线当前登录账号");
        }
        SysUser user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "用户不存在"));
        String operatorUsername = resolveOperatorUsername();

        StpUtil.kickout(user.getId());
        loginLogService.record(
                user.getId(),
                user.getUsername(),
                SysLoginLogService.EVENT_KICKOUT,
                SysLoginLogService.STATUS_SUCCESS,
                operatorClientInfo,
                "该账号全部会话已被管理员 " + operatorUsername + " 强制下线"
        );
    }

    /**
     * 计算令牌的不可逆 SHA-256 会话摘要 ID（取前 32 位小写十六进制字符）。
     */
    public static String computeSessionId(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 32);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 缺少 SHA-256 算法", e);
        }
    }

    /**
     * 对令牌进行脱敏处理，仅保留首尾少量字符。
     */
    public static String maskToken(String token) {
        if (token == null || token.length() <= 12) {
            return "****";
        }
        return token.substring(0, 6) + "****" + token.substring(token.length() - 4);
    }

    private String resolveOperatorUsername() {
        if (!StpUtil.isLogin()) {
            return "system";
        }
        long operatorId = StpUtil.getLoginIdAsLong();
        return userRepository.findById(operatorId).map(SysUser::getUsername).orElse(String.valueOf(operatorId));
    }

    private String extractToken(String key) {
        if (key == null) {
            return null;
        }
        int idx = key.lastIndexOf(':');
        return idx >= 0 ? key.substring(idx + 1) : key;
    }

    private Long parsePositiveLong(Object loginId) {
        try {
            long value = Long.parseLong(String.valueOf(loginId));
            return value > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String readString(SaSession session, String key) {
        if (session == null) {
            return null;
        }
        Object val = session.get(key);
        return val != null ? String.valueOf(val) : null;
    }

    private Long readLong(SaSession session, String key) {
        if (session == null) {
            return null;
        }
        Object val = session.get(key);
        if (val instanceof Number num) {
            return num.longValue();
        }
        if (val instanceof String s && StringUtils.hasText(s)) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private LocalDateTime parseLoginTime(String raw, SaSession tokenSession) {
        if (StringUtils.hasText(raw)) {
            try {
                return LocalDateTime.parse(raw.trim(), DATETIME_FMT);
            } catch (Exception ignored) {
                // 回退至会话创建时间
            }
        }
        long createTime = tokenSession != null ? tokenSession.getCreateTime() : System.currentTimeMillis();
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(createTime), ZoneId.systemDefault());
    }

    private boolean matchesKeyword(OnlineSessionVO vo, String kw) {
        if (kw == null) {
            return true;
        }
        return containsIgnoreCase(vo.username(), kw)
                || containsIgnoreCase(vo.nickname(), kw)
                || containsIgnoreCase(vo.deptName(), kw)
                || containsIgnoreCase(vo.ipAddress(), kw)
                || containsIgnoreCase(vo.browser(), kw)
                || containsIgnoreCase(vo.os(), kw);
    }

    private boolean containsIgnoreCase(String value, String kw) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(kw);
    }

    /**
     * 在线登录会话脱敏视图对象（不包含原始令牌）。
     *
     * @param sessionId      不可逆会话摘要 ID
     * @param userId         用户 ID
     * @param username       用户名
     * @param nickname       用户昵称
     * @param deptId         部门 ID
     * @param deptName       部门名称
     * @param ipAddress      登录 IP 地址
     * @param browser        浏览器类型
     * @param os             操作系统类型
     * @param tokenMasked    脱敏后的令牌摘要
     * @param loginTime      登录时间
     * @param timeoutSeconds 剩余有效秒数（-1 表示永久有效）
     * @param currentSession 是否为当前请求使用的会话
     */
    public record OnlineSessionVO(
            String sessionId,
            Long userId,
            String username,
            String nickname,
            Long deptId,
            String deptName,
            String ipAddress,
            String browser,
            String os,
            String tokenMasked,
            LocalDateTime loginTime,
            long timeoutSeconds,
            boolean currentSession
    ) {
    }
}
