package io.vibeboot.core.common;

import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

/**
 * 全局 Jackson 日期与时间序列化配置：
 * 统一日期格式为 {@code yyyy-MM-dd}、日期时间格式为 {@code yyyy-MM-dd HH:mm:ss}（时区 {@code Asia/Shanghai}），
 * 避免接口输出带 {@code T} 或纳秒的 ISO-8601 字符串。
 */
@Configuration
public class JacksonConfig {

    /** 统一纯日期格式 */
    public static final String DATE_PATTERN = "yyyy-MM-dd";

    /** 统一日期时间格式 */
    public static final String DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /**
     * 自定义全局 Jackson ObjectMapper 的日期时间序列化与反序列化规则。
     *
     * @return Jackson 构建定制器
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern(DATE_PATTERN);
        DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern(DATETIME_PATTERN);

        return builder -> builder
                .simpleDateFormat(DATETIME_PATTERN)
                .timeZone(TimeZone.getTimeZone("Asia/Shanghai"))
                .serializerByType(LocalDate.class, new LocalDateSerializer(dateFormatter))
                .deserializerByType(LocalDate.class, new LocalDateDeserializer(dateFormatter))
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(dateTimeFormatter))
                .deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(dateTimeFormatter));
    }
}
