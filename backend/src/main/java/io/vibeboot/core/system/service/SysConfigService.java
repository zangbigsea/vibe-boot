package io.vibeboot.core.system.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.PageConstants;
import io.vibeboot.core.common.PageResult;
import io.vibeboot.core.system.entity.SysConfig;
import io.vibeboot.core.system.repository.SysConfigRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 系统动态参数配置服务：
 * 基于 Caffeine 内存缓存提供低延迟参数读取（字符串 / 整数 / 布尔），
 * 在写入时执行值类型校验、内置安全阈值范围保护与缓存即时失效。
 */
@Service
@RequiredArgsConstructor
public class SysConfigService {

    /** 内置键：系统名称 */
    public static final String KEY_SITE_TITLE = "site.title";
    /** 内置键：系统副标题 */
    public static final String KEY_SITE_SUBTITLE = "site.subtitle";
    /** 内置键：登录行为验证码开关 */
    public static final String KEY_CAPTCHA_ENABLED = "security.captcha.enabled";
    /** 内置键：登录失败锁定阈值 */
    public static final String KEY_LOGIN_MAX_FAILURES = "security.login.max_failures";
    /** 内置键：登录锁定时长（分钟） */
    public static final String KEY_LOGIN_LOCK_MINUTES = "security.login.lock_minutes";
    /** 内置键：密码最小长度 */
    public static final String KEY_PASSWORD_MIN_LENGTH = "security.password.min_length";

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z][a-z0-9._-]{1,99}$");
    private static final Set<String> VALID_TYPES = Set.of("STRING", "NUMBER", "BOOLEAN", "JSON");
    private static final Set<String> VALID_GROUPS = Set.of("SITE", "SECURITY", "BUSINESS");
    private static final String MISSING_SENTINEL = "__VB_MISSING__";

    private final SysConfigRepository configRepository;
    private final ObjectMapper objectMapper;

    private final Cache<String, String> valueCache = Caffeine.newBuilder()
            .maximumSize(500)
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .build();

    private final Cache<String, Map<String, String>> publicCache = Caffeine.newBuilder()
            .maximumSize(4)
            .expireAfterWrite(10, TimeUnit.MINUTES)
            .build();

    /**
     * 读取指定键名的字符串参数值（命中 Caffeine 缓存，缺失时返回默认值）。
     *
     * @param key          参数键名
     * @param defaultValue 默认值
     * @return 参数值
     */
    public String getString(String key, String defaultValue) {
        String cached = valueCache.get(key, k -> configRepository.findByConfigKey(k)
                .map(SysConfig::getConfigValue)
                .orElse(MISSING_SENTINEL));
        return MISSING_SENTINEL.equals(cached) ? defaultValue : cached;
    }

    /**
     * 读取指定键名的布尔参数值。
     *
     * @param key          参数键名
     * @param defaultValue 默认值
     * @return 布尔结果
     */
    public boolean getBoolean(String key, boolean defaultValue) {
        String val = getString(key, null);
        if (val == null || val.isBlank()) {
            return defaultValue;
        }
        if ("true".equalsIgnoreCase(val.trim())) {
            return true;
        }
        if ("false".equalsIgnoreCase(val.trim())) {
            return false;
        }
        return defaultValue;
    }

    /**
     * 读取指定键名的整数参数值。
     *
     * @param key          参数键名
     * @param defaultValue 默认值
     * @return 整数结果
     */
    public int getInt(String key, int defaultValue) {
        String val = getString(key, null);
        if (val == null || val.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    /**
     * 获取当前系统配置的密码最小长度（兜底限制在 4~64 位）。
     *
     * @return 密码最小长度
     */
    public int getPasswordMinLength() {
        int raw = getInt(KEY_PASSWORD_MIN_LENGTH, 6);
        return Math.max(4, Math.min(64, raw));
    }

    /**
     * 获取允许匿名公开访问的站点配置键值对（如系统名称与副标题）。
     *
     * @return 公开配置 Map
     */
    @Transactional(readOnly = true)
    public Map<String, String> getPublicConfigs() {
        return publicCache.get("public", k -> {
            Map<String, String> map = new LinkedHashMap<>();
            for (SysConfig c : configRepository.findAllByIsPublicTrueOrderByIdAsc()) {
                map.put(c.getConfigKey(), c.getConfigValue());
            }
            return Collections.unmodifiableMap(map);
        });
    }

    /**
     * 分页检索系统参数列表。
     *
     * @param page        页码（从 1 开始）
     * @param size        每页条数
     * @param keyword     键名、名称或说明模糊关键字
     * @param configGroup 分组筛选（SITE / SECURITY / BUSINESS）
     * @return 分页视图结果
     */
    @Transactional(readOnly = true)
    public PageResult<ConfigVO> list(int page, int size, String keyword, String configGroup) {
        Specification<SysConfig> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (StringUtils.hasText(keyword)) {
                String like = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                preds.add(cb.or(
                        cb.like(cb.lower(root.get("configKey")), like),
                        cb.like(cb.lower(root.get("configName")), like),
                        cb.like(cb.lower(root.get("remark")), like)
                ));
            }
            if (StringUtils.hasText(configGroup)) {
                preds.add(cb.equal(root.get("configGroup"), configGroup.trim().toUpperCase(Locale.ROOT)));
            }
            return cb.and(preds.toArray(new Predicate[0]));
        };
        Page<SysConfig> result = configRepository.findAll(
                spec,
                PageConstants.of(page, size, Sort.by(Sort.Order.desc("builtIn"), Sort.Order.asc("id")))
        );
        return PageResult.from(result.map(this::toVO));
    }

    /**
     * 新增自定义系统参数并立即刷新缓存。
     *
     * @param req 参数保存请求
     * @return 新增后的参数视图对象
     */
    @Transactional(rollbackFor = Exception.class)
    public ConfigVO create(ConfigSaveReq req) {
        String key = req.configKey() != null ? req.configKey().trim().toLowerCase(Locale.ROOT) : "";
        if (!KEY_PATTERN.matcher(key).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "参数键名须以小写字母开头，仅允许小写字母、数字、点号、下划线和连字符");
        }
        if (configRepository.existsByConfigKey(key)) {
            throw new BizException(ErrorCode.CONFLICT, "参数键名已存在：" + key);
        }
        configRepository.archiveDeletedKey(key, key + "__del_" + System.currentTimeMillis());

        String type = normalizeType(req.valueType());
        String group = normalizeGroup(req.configGroup());
        String normalizedValue = validateAndNormalizeValue(key, type, req.configValue());

        SysConfig entity = new SysConfig();
        entity.setConfigKey(key);
        entity.setConfigName(req.configName().trim());
        entity.setConfigValue(normalizedValue);
        entity.setValueType(type);
        entity.setConfigGroup(group);
        entity.setBuiltIn(false);
        entity.setIsPublic(Boolean.TRUE.equals(req.isPublic()));
        entity.setRemark(trimToNull(req.remark()));

        SysConfig saved = configRepository.save(entity);
        evictCache(saved.getConfigKey());
        return toVO(saved);
    }

    /**
     * 修改指定系统参数（内置参数禁止修改键名与值类型）并立即刷新缓存。
     *
     * @param id  参数主键 ID
     * @param req 参数保存请求
     * @return 更新后的参数视图对象
     */
    @Transactional(rollbackFor = Exception.class)
    public ConfigVO update(Long id, ConfigSaveReq req) {
        SysConfig entity = configRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "系统参数不存在"));

        String effectiveType = Boolean.TRUE.equals(entity.getBuiltIn())
                ? entity.getValueType()
                : normalizeType(req.valueType());
        String effectiveGroup = Boolean.TRUE.equals(entity.getBuiltIn())
                ? entity.getConfigGroup()
                : normalizeGroup(req.configGroup());

        String normalizedValue = validateAndNormalizeValue(entity.getConfigKey(), effectiveType, req.configValue());

        entity.setConfigName(req.configName().trim());
        entity.setConfigValue(normalizedValue);
        entity.setValueType(effectiveType);
        entity.setConfigGroup(effectiveGroup);
        if (!Boolean.TRUE.equals(entity.getBuiltIn())) {
            entity.setIsPublic(Boolean.TRUE.equals(req.isPublic()));
        }
        entity.setRemark(trimToNull(req.remark()));

        SysConfig saved = configRepository.save(entity);
        evictCache(saved.getConfigKey());
        return toVO(saved);
    }

    /**
     * 逻辑删除自定义系统参数（系统内置参数受保护不可删除）。
     *
     * @param id 参数主键 ID
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysConfig entity = configRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "系统参数不存在"));
        if (Boolean.TRUE.equals(entity.getBuiltIn())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "系统内置参数不可删除");
        }
        entity.setDeleted(true);
        configRepository.save(entity);
        evictCache(entity.getConfigKey());
    }

    /**
     * 清空全部系统参数 Caffeine 缓存，强制下次读取重新回源数据库。
     */
    public void refreshCache() {
        valueCache.invalidateAll();
        publicCache.invalidateAll();
    }

    private void evictCache(String key) {
        valueCache.invalidate(key);
        publicCache.invalidateAll();
    }

    private String normalizeType(String raw) {
        String t = StringUtils.hasText(raw) ? raw.trim().toUpperCase(Locale.ROOT) : "STRING";
        if (!VALID_TYPES.contains(t)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的参数值类型：" + raw);
        }
        return t;
    }

    private String normalizeGroup(String raw) {
        String g = StringUtils.hasText(raw) ? raw.trim().toUpperCase(Locale.ROOT) : "BUSINESS";
        if (!VALID_GROUPS.contains(g)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不支持的参数分组：" + raw);
        }
        return g;
    }

    private String validateAndNormalizeValue(String key, String type, String rawValue) {
        if (rawValue == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "参数值不能为空");
        }
        String trimmed = rawValue.trim();
        switch (type) {
            case "BOOLEAN" -> {
                if (!"true".equalsIgnoreCase(trimmed) && !"false".equalsIgnoreCase(trimmed)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "布尔类型参数值仅允许 true 或 false");
                }
                return trimmed.toLowerCase(Locale.ROOT);
            }
            case "NUMBER" -> {
                BigDecimal num;
                try {
                    num = new BigDecimal(trimmed);
                } catch (NumberFormatException e) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "数字类型参数值格式不正确：" + trimmed);
                }
                validateBuiltInNumberBounds(key, num);
                return num.stripTrailingZeros().toPlainString();
            }
            case "JSON" -> {
                try {
                    objectMapper.readTree(trimmed);
                } catch (Exception e) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "JSON 类型参数值格式不合法");
                }
                return trimmed;
            }
            default -> {
                if (trimmed.isEmpty()) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "参数值不能为空");
                }
                return trimmed;
            }
        }
    }

    private void validateBuiltInNumberBounds(String key, BigDecimal num) {
        if (KEY_PASSWORD_MIN_LENGTH.equals(key)) {
            int val = num.intValue();
            if (num.scale() > 0 || val < 4 || val > 64) {
                throw new BizException(ErrorCode.BAD_REQUEST, "密码最小长度须为 4 到 64 之间的整数");
            }
        } else if (KEY_LOGIN_MAX_FAILURES.equals(key)) {
            int val = num.intValue();
            if (num.scale() > 0 || val < 0 || val > 100) {
                throw new BizException(ErrorCode.BAD_REQUEST, "登录失败锁定阈值须为 0 到 100 之间的整数");
            }
        } else if (KEY_LOGIN_LOCK_MINUTES.equals(key)) {
            int val = num.intValue();
            if (num.scale() > 0 || val < 1 || val > 1440) {
                throw new BizException(ErrorCode.BAD_REQUEST, "账号临时锁定时长须为 1 到 1440 之间的整数");
            }
        }
    }

    private String trimToNull(String raw) {
        return StringUtils.hasText(raw) ? raw.trim() : null;
    }

    private ConfigVO toVO(SysConfig e) {
        return new ConfigVO(
                e.getId(),
                e.getConfigKey(),
                e.getConfigName(),
                e.getConfigValue(),
                e.getValueType(),
                e.getConfigGroup(),
                Boolean.TRUE.equals(e.getBuiltIn()),
                Boolean.TRUE.equals(e.getIsPublic()),
                e.getRemark(),
                e.getUpdatedAt()
        );
    }

    /** 系统参数保存请求参数 */
    public record ConfigSaveReq(
            String configKey,
            @NotBlank(message = "参数名称不能为空") String configName,
            @NotNull(message = "参数值不能为空") String configValue,
            String valueType,
            String configGroup,
            Boolean isPublic,
            String remark
    ) {
    }

    /** 系统参数对外视图对象 */
    public record ConfigVO(
            Long id,
            String configKey,
            String configName,
            String configValue,
            String valueType,
            String configGroup,
            boolean builtIn,
            boolean isPublic,
            String remark,
            LocalDateTime updatedAt
    ) {
    }
}
