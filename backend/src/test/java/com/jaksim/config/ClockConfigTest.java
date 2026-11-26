package com.jaksim.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ClockConfigTest {

	@Autowired
	Clock clock;

	@Test
	void 시계의_시간대는_한국_시간이다() {
		assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
	}

}
