package com.jaksim.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 모든 날짜·시각 판단은 이 시계 하나만 쓴다(한국 시간). 테스트에서는 고정 시계로 바꿔 끼운다.
 */
@Configuration
public class ClockConfig {

	public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	@Bean
	public Clock clock() {
		return Clock.system(ZONE);
	}

}
