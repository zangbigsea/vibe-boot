package io.vibeboot.guardrails;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import io.vibeboot.core.auth.Anonymous;
import io.vibeboot.core.common.R;
import jakarta.persistence.Entity;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.*;
import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.*;

/**
 * 基于 ArchUnit 的系统架构护栏测试：
 * 强制保障底座与业务边界隔离、模块间解耦、接口权限注解完整性、统一响应包装、Entity/VO 分离与控制层路由 name 规范。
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

    /** 规则 5：所有控制器接口的入参和返回值严禁直接暴露 JPA @Entity 实体类 */
    @ArchTest
    static final ArchRule controllersMustNotExposeJpaEntities =
            methods()
                    .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                    .and().arePublic()
                    .and().areMetaAnnotatedWith(RequestMapping.class)
                    .should(notExposeJpaEntitiesCondition());

    /** 规则 6：所有控制器类的 @RequestMapping 必须显式填写 name 属性 */
    @ArchTest
    static final ArchRule controllerClassesMustDeclareMappingName =
            classes()
                    .that().areAnnotatedWith(RestController.class)
                    .should(haveNonBlankClassMappingName());

    /** 规则 7：所有控制器的 HTTP 映射方法必须显式填写 name 属性 */
    @ArchTest
    static final ArchRule controllerMethodsMustDeclareMappingName =
            methods()
                    .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                    .and().arePublic()
                    .and().areMetaAnnotatedWith(RequestMapping.class)
                    .should(haveNonBlankMethodMappingName());

    private static ArchCondition<JavaMethod> notExposeJpaEntitiesCondition() {
        return new ArchCondition<>("不得在接口入参或返回值中直接暴露 JPA @Entity 类") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                Method reflected = method.reflect();
                List<Class<?>> types = new ArrayList<>();
                collectRawClasses(reflected.getGenericReturnType(), types);
                for (Type paramType : reflected.getGenericParameterTypes()) {
                    collectRawClasses(paramType, types);
                }
                for (Class<?> cls : types) {
                    if (cls.isAnnotationPresent(Entity.class)) {
                        events.add(SimpleConditionEvent.violated(
                                method,
                                method.getFullName() + " 直接暴露了 JPA @Entity: " + cls.getName()
                        ));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> haveNonBlankClassMappingName() {
        return new ArchCondition<>("控制器类上的 @RequestMapping 必须填写非空 name 属性") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(
                        javaClass.reflect(), RequestMapping.class);
                if (mapping == null || mapping.name().isBlank()) {
                    events.add(SimpleConditionEvent.violated(
                            javaClass,
                            javaClass.getName() + " 缺少非空 @RequestMapping(name = \"...\")"
                    ));
                }
            }
        };
    }

    private static ArchCondition<JavaMethod> haveNonBlankMethodMappingName() {
        return new ArchCondition<>("控制器 HTTP 接口方法必须填写非空 name 属性") {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(
                        method.reflect(), RequestMapping.class);
                if (mapping == null || mapping.name().isBlank()) {
                    events.add(SimpleConditionEvent.violated(
                            method,
                            method.getFullName() + " 的路由注解缺少非空 name 属性"
                    ));
                }
            }
        };
    }

    private static void collectRawClasses(Type type, List<Class<?>> sink) {
        if (type instanceof Class<?> cls) {
            sink.add(cls);
        } else if (type instanceof ParameterizedType pt) {
            collectRawClasses(pt.getRawType(), sink);
            for (Type arg : pt.getActualTypeArguments()) {
                collectRawClasses(arg, sink);
            }
        } else if (type instanceof WildcardType wt) {
            for (Type ub : wt.getUpperBounds()) {
                collectRawClasses(ub, sink);
            }
            for (Type lb : wt.getLowerBounds()) {
                collectRawClasses(lb, sink);
            }
        } else if (type instanceof GenericArrayType gat) {
            collectRawClasses(gat.getGenericComponentType(), sink);
        }
    }
}
