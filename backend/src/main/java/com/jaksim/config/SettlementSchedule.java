package com.jaksim.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jaksim.fine.SettlementService;

/**
 * 자정 정산 예약(data-model.md "정산 대상 날짜"의 실행 시점): 매일 한국 시간 00:00과 서버가 켜질 때 한 번, 어제까지 정산한다.
 * jaksim.settlement.scheduling=false 이면 등록하지 않는다(테스트 설정). 운영 기본값은 켜짐이다.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "jaksim.settlement.scheduling", havingValue = "true", matchIfMissing = true)
public class SettlementSchedule {

	private final SettlementService settlementService;

	public SettlementSchedule(SettlementService settlementService) {
		this.settlementService = settlementService;
	}

	@Scheduled(cron = "0 0 0 * * *", zone = "Asia/Seoul")
	public void settleAtMidnight() {
		settlementService.settleThroughYesterday();
	}

	/** 서버가 꺼져 있던 동안 빠진 날을 따라잡는다(FR-023). */
	@EventListener(ApplicationReadyEvent.class)
	public void settleOnStartup() {
		settlementService.settleThroughYesterday();
	}

}
