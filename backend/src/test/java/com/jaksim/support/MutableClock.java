package com.jaksim.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import com.jaksim.config.ClockConfig;

/** 테스트에서 "지금"을 마음대로 정하는 한국 시간 시계. */
public class MutableClock extends Clock {

	private volatile Instant instant;

	public MutableClock(LocalDateTime koreanDateTime) {
		set(koreanDateTime);
	}

	public void set(LocalDateTime koreanDateTime) {
		this.instant = koreanDateTime.atZone(ClockConfig.ZONE).toInstant();
	}

	/** 그날 정오로 맞춘다. */
	public void setToday(LocalDate date) {
		set(date.atTime(12, 0));
	}

	@Override
	public ZoneId getZone() {
		return ClockConfig.ZONE;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException("한국 시간만 쓴다");
	}

	@Override
	public Instant instant() {
		return instant;
	}

}
