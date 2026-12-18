package io.vibeboot.core.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * 统一分页常量与安全分页参数构造器（默认每页 10 条，服务端强制单页上限 100 条以防 OOM/DoS）。
 */
public final class PageConstants {

    /** 默认起始页码（1-based） */
    public static final int DEFAULT_PAGE = 1;
    /** 默认起始页码字符串（用于 @RequestParam defaultValue） */
    public static final String DEFAULT_PAGE_STR = "1";

    /** 默认每页条数 */
    public static final int DEFAULT_PAGE_SIZE = 10;
    /** 默认每页条数字符串（用于 @RequestParam defaultValue） */
    public static final String DEFAULT_PAGE_SIZE_STR = "10";

    /** 服务端允许的最大单页条数 */
    public static final int MAX_PAGE_SIZE = 100;

    private PageConstants() {
    }

    /**
     * 构造受安全边界限制的 Spring Data {@link PageRequest}。
     *
     * @param page 前端传入页码（1-based，小于 1 时自动修正为 1）
     * @param size 前端传入每页条数（小于等于 0 时回退默认值 10，超过 100 时截断为 100）
     * @param sort 排序规则
     * @return 安全分页请求对象
     */
    public static PageRequest of(int page, int size, Sort sort) {
        int safePage = Math.max(page, DEFAULT_PAGE);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        return PageRequest.of(safePage - 1, safeSize, sort);
    }
}
