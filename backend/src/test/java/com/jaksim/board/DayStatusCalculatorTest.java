package com.jaksim.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * data-model.md "날짜 한 칸의 상태" 표의 모든 줄과, 위의 줄이 아래 줄보다 먼저 맞는지를 확인한다.
 * 오늘 = 2026-11-26, 벌금 대상 시작일 = 2026-11-20.
 */
class DayStatusCalculatorTest {

	static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
	static final LocalDate FINE_START = LocalDate.of(2026, 11, 20);

	@ParameterizedTest(name = "[{index}] {0} 인증={1} 면제={2} 반려={3} → {4}")
	@CsvSource({
			// 1. 날짜 < 벌금 대상 시작일 → 대상 아님 (다른 조건이 모두 참이어도)
			"2026-11-19, false, false, false, NOT_APPLICABLE",
			"2026-11-19, true,  true,  true,  NOT_APPLICABLE",
			"2026-11-10, false, true,  false, NOT_APPLICABLE",
			// 2. 날짜 > 오늘 이고 승인된 면제 있음 → 면제
			"2026-11-27, false, true,  false, EXEMPT",
			// 3. 날짜 > 오늘 → 아직 오지 않은 날
			"2026-11-27, false, false, false, FUTURE",
			"2026-12-09, false, false, false, FUTURE",
			// 3. 앞날에는 반려가 있어도 아직 오지 않은 날 (면제만 앞날에 보인다)
			"2026-11-27, false, false, true,  FUTURE",
			// 4. APPROVED 인증 있음 → 인증 (면제·반려가 같이 있어도)
			"2026-11-26, true,  false, false, CERTIFIED",
			"2026-11-20, true,  false, false, CERTIFIED",
			"2026-11-25, true,  true,  true,  CERTIFIED",
			// 5. APPROVED 면제 있음 → 면제 (반려가 같이 있어도)
			"2026-11-25, false, true,  false, EXEMPT",
			"2026-11-25, false, true,  true,  EXEMPT",
			"2026-11-26, false, true,  false, EXEMPT",
			// 6. REJECTED 인증 있음 → 반려
			"2026-11-25, false, false, true,  REJECTED",
			"2026-11-26, false, false, true,  REJECTED",
			// 7. 그 밖 → 미인증 (오늘도 미인증)
			"2026-11-25, false, false, false, MISSED",
			"2026-11-20, false, false, false, MISSED",
			"2026-11-26, false, false, false, MISSED",
	})
	void 표의_위에서부터_먼저_맞는_상태가_나온다(LocalDate date, boolean approvedCertification,
			boolean approvedExemption, boolean rejectedCertification, DayStatus expected) {
		assertThat(DayStatusCalculator.calculate(date, TODAY, FINE_START, approvedCertification, approvedExemption,
				rejectedCertification))
			.isEqualTo(expected);
	}

	@Test
	void 벌금_대상_시작일은_그룹_시작일과_참여한_날_가운데_늦은_날이다() {
		LocalDate start = LocalDate.of(2026, 11, 20);
		assertThat(DayStatusCalculator.fineStartDate(start, LocalDate.of(2026, 11, 18))).isEqualTo(start);
		assertThat(DayStatusCalculator.fineStartDate(start, LocalDate.of(2026, 11, 23)))
			.isEqualTo(LocalDate.of(2026, 11, 23));
		assertThat(DayStatusCalculator.fineStartDate(start, start)).isEqualTo(start);
	}

}
