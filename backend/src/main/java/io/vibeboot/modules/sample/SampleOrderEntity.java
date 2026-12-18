package io.vibeboot.modules.sample;

import io.swagger.v3.oas.annotations.media.Schema;
import io.vibeboot.core.common.DataScopedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 示例销售订单实体（黄金业务切片范例），继承 {@link DataScopedEntity} 自动支持部门及个人行级数据权限隔离。
 */
@Getter
@Setter
@Entity
@Table(name = "biz_sample_order")
@SQLRestriction("deleted = false")
@Schema(description = "示例销售订单实体")
public class SampleOrderEntity extends DataScopedEntity {

    /** 订单编号（唯一） */
    @NotBlank(message = "订单编号不能为空")
    @Column(name = "order_no", nullable = false, unique = true, length = 64)
    @Schema(description = "订单编号", example = "ORD-2026-007")
    private String orderNo;

    /** 客户名称 */
    @NotBlank(message = "客户名称不能为空")
    @Column(name = "customer_name", nullable = false, length = 100)
    @Schema(description = "客户名称", example = "未来科技有限公司")
    private String customerName;

    /** 所属大区字典值 */
    @NotBlank(message = "所属大区不能为空")
    @Column(nullable = false, length = 32)
    @Schema(description = "销售大区字典值 (EAST/SOUTH/NORTH/WEST)", example = "EAST")
    private String region;

    /** 订单金额（元） */
    @NotNull(message = "订单金额不能为空")
    @DecimalMin(value = "0.01", message = "订单金额必须大于 0")
    @Column(nullable = false, precision = 18, scale = 2)
    @Schema(description = "订单金额（元）", example = "50000.00")
    private BigDecimal amount;

    /** 订单状态字典值 */
    @NotBlank(message = "订单状态不能为空")
    @Column(nullable = false, length = 32)
    @Schema(description = "订单状态 (PENDING/CONFIRMED/COMPLETED/CANCELLED)", example = "PENDING")
    private String status = "PENDING";

    /** 下单日期 */
    @NotNull(message = "下单日期不能为空")
    @Column(name = "order_date", nullable = false)
    @Schema(description = "下单日期", example = "2026-12-18")
    private LocalDate orderDate;

    /** 订单备注 */
    @Column(length = 255)
    @Schema(description = "备注")
    private String remark;
}
