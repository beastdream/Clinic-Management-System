package com.clinicmanagement.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Bật xử lý bất đồng bộ (@Async), dùng cho gửi email để không chặn luồng xử lý request. */
@Configuration
@EnableAsync
public class AsyncConfig {
}
