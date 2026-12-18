package io.vibeboot.core.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 统一分页列表响应对象。
 *
 * @param <T> 列表记录数据类型
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "分页查询结果")
public class PageResult<T> {

    @Schema(description = "当前页数据列表")
    private List<T> records;

    @Schema(description = "总记录数")
    private long total;

    @Schema(description = "当前页码（从1开始）")
    private int page;

    @Schema(description = "每页条数")
    private int size;

    /**
     * 将 Spring Data JPA 的 {@link Page} 对象转换为前端友好的 {@link PageResult}。
     *
     * @param springPage JPA 分页对象
     * @param <T>        记录类型
     * @return 统一分页结果
     */
    public static <T> PageResult<T> from(Page<T> springPage) {
        return new PageResult<>(
                springPage.getContent(),
                springPage.getTotalElements(),
                springPage.getNumber() + 1,
                springPage.getSize()
        );
    }
}
