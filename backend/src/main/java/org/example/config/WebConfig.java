package org.example.config;

import org.example.service.DedupSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private DedupSessionService dedupSessionService;

    @Autowired
    @Qualifier("kickRedisTemplate")
    private RedisTemplate<String, Object> kickRedisTemplate;

    @Autowired
    @Qualifier("dataSourceRedisTemplate")
    private RedisTemplate<String, Object> dataSourceRedisTemplate;

    @Value("${security.csrf.enabled:true}")
    private boolean csrfEnabled;

    @Value("${security.csrf.allowed-hosts:}")
    private List<String> csrfAllowedHosts;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 认证 + 特权接口授权闸门：order 最小，最先执行。
        // 未携带有效令牌 -> 401；命中 /api/{system,dev,pyscript,admin,mysql,mq} 但角色非 ADMIN/DEVELOPER -> 403。
        registry.addInterceptor(new AuthInterceptor(kickRedisTemplate))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/status",
                        "/api/init/**",
                        "/api/sse/**",
                        "/actuator/**",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                )
                .order(-100);

        // CSRF 纵深防御：对 /api/** 的状态变更方法做 Origin/Referer 同站校验。
        // 排在认证之后(order -50)，确保只有已登录请求才进入这层判定。
        registry.addInterceptor(new CsrfOriginInterceptor(csrfEnabled, csrfAllowedHosts))
                .addPathPatterns("/api/**")
                .order(-50);

        registry.addInterceptor(new UserContextInterceptor(dedupSessionService, kickRedisTemplate, dataSourceRedisTemplate))
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/status",
                        "/api/init/**",
                        "/api/sse/**",
                        "/actuator/**",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                )
                .order(0);

        registry.addInterceptor(new RateLimitInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/actuator/**", "/swagger-ui/**", "/v3/api-docs/**");

    }

    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setDefaultTimeout(30000);
        configurer.setTaskExecutor(asyncTaskExecutor());
    }

    @Bean("asyncTaskExecutor")
    public ThreadPoolTaskExecutor asyncTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(8);
        executor.setMaxPoolSize(32);
        executor.setQueueCapacity(256);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("async-task-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
