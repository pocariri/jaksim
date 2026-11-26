package com.jaksim.support;

import java.time.LocalDate;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 실제 시계 대신 고정 시계를 끼운다. @Import(TestClockConfig.class)로 쓴다.
 * 컨텍스트를 같이 쓰는 테스트끼리 시계도 같이 쓰므로, 각 테스트는 @BeforeEach에서 날짜를 다시 맞춘다.
 */
@TestConfiguration
public class TestClockConfig {

	public static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

	@Bean
	@Primary
	public MutableClock testClock() {
		return new MutableClock(TODAY.atTime(12, 0));
	}

}
