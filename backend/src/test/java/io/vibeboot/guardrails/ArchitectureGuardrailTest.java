package io.vibeboot.guardrails;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import io.vibeboot.core.auth.Anonymous;
import io.vibeboot.core.common.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * 基于 ArchUnit 的系统架构护栏测试：
 * 强制保障底座与业务边界隔离、模块间解耦、接口权限注解完整性及统一响应包装规范。
 */
@AnalyzeClasses(
        packages = "io.vibeboot",
        importOptions = ImportOption.DoNotIncludeTests.class
)
public class ArchitectureGuardrailTest {

    /** 规则 1：冻结底座 core 包禁止反向依赖任何业务模块 modules 包 */
    @ArchTest
    static final ArchRule coreMustNotDependOnModules =
            noClasses()
                    .that().resideInAPackage("io.vibeboot.core..")
                    .should().dependOnClassesThat().resideInAPackage("io.vibeboot.modules..");

    /** 规则 2：不同业务模块之间禁止直接相互依赖 */
    @ArchTest
    static final ArchRule modulesMustNotDependOnEachOther =
            SlicesRuleDefinition.slices()
                    .matching("io.vibeboot.modules.(*)..")
                    .should().notDependOnEachOther();

    /** 规则 3：业务模块控制器所有 HTTP 接口必须显式标注权限或匿名注解 */
    @ArchTest
    static final ArchRule moduleControllersMustDeclareSecurityAnnotation =
            methods()
                    .that().areDeclaredInClassesThat().resideInAPackage("io.vibeboot.modules..")
                    .and().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                    .and().arePublic()
                    .and().areMetaAnnotatedWith(RequestMapping.class)
                    .should().beAnnotatedWith(SaCheckPermission.class)
                    .orShould().beAnnotatedWith(SaCheckRole.class)
                    .orShould().beAnnotatedWith(Anonymous.class);

    /** 规则 4：业务模块控制器所有 HTTP 接口必须返回 R 或 ResponseEntity */
    @ArchTest
    static final ArchRule moduleControllersMustReturnStandardWrapper =
            methods()
                    .that().areDeclaredInClassesThat().resideInAPackage("io.vibeboot.modules..")
                    .and().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                    .and().arePublic()
                    .and().areMetaAnnotatedWith(RequestMapping.class)
                    .should().haveRawReturnType(R.class)
                    .orShould().haveRawReturnType(ResponseEntity.class);
}
