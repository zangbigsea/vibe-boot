package io.vibeboot.modules.sample;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * 示例销售订单持久化仓储接口，继承 {@link JpaSpecificationExecutor} 以支持动态条件与数据权限过滤。
 */
public interface SampleOrderRepository
        extends JpaRepository<SampleOrderEntity, Long>, JpaSpecificationExecutor<SampleOrderEntity> {

    /**
     * 判断指定订单编号是否已存在。
     *
     * @param orderNo 订单编号
     * @return 是否存在
     */
    boolean existsByOrderNo(String orderNo);
}
