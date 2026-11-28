package com.jaksim.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;

import com.jaksim.fine.SettlementService;

/**
 * 자정 정산의 예약 실행(한국 시간 00:00)과 서버 시작 때 한 번 실행.
 * 테스트 설정(test의 config/application.yml)은 이것을 꺼서 다른 테스트의 데이터를 건드리지 않게 한다.
 */
class SettlementScheduleTest {

	@Test
	void 매일_한국_시간_00시_00분에_어제까지_정산한다() throws Exception {
		Method method = SettlementSchedule.class.getMethod("settleAtMidnight");
		Scheduled scheduled = method.getAnnotation(Scheduled.class);

		assertThat(scheduled.cron()).isEqualTo("0 0 0 * * *");
		assertThat(scheduled.zone()).isEqualTo("Asia/Seoul");

		SettlementService service = mock(SettlementService.class);
		new SettlementSchedule(service).settleAtMidnight();
		verify(service, times(1)).settleThroughYesterday();
	}

	@Test
	void 서버가_준비되면_한_번_어제까지_정산한다() throws Exception {
		Method method = SettlementSchedule.class.getMethod("settleOnStartup");
		EventListener listener = method.getAnnotation(EventListener.class);

		assertThat(listener.value()).containsExactly(ApplicationReadyEvent.class);

		SettlementService service = mock(SettlementService.class);
		new SettlementSchedule(service).settleOnStartup();
		verify(service, times(1)).settleThroughYesterday();
	}

	/** 테스트에서는 꺼져 있어 다른 테스트가 만든 데이터를 정산하지 않는다. */
	@Nested
	@SpringBootTest
	class DisabledInTests {

		@Autowired
		ApplicationContext context;

		@Test
		void 테스트_설정에서는_예약_실행과_시작_때_실행이_없다() {
			assertThat(context.getBeanNamesForType(SettlementSchedule.class)).isEmpty();
		}

	}

	/** 설정을 켜면(운영 기본값) 등록된다. 이 컨텍스트는 자기만의 빈 메모리 DB를 쓴다. */
	@Nested
	@SpringBootTest(properties = "jaksim.settlement.scheduling=true")
	class EnabledByDefault {

		@Autowired
		ApplicationContext context;

		@Test
		void 설정이_켜져_있으면_등록된다() {
			assertThat(context.getBeanNamesForType(SettlementSchedule.class)).hasSize(1);
		}

	}

}
