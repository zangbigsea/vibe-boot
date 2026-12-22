package io.vibeboot.core.file;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * 系统文件元数据持久化仓库。
 */
public interface SysFileRepository extends JpaRepository<SysFileEntity, Long>, JpaSpecificationExecutor<SysFileEntity> {
}
