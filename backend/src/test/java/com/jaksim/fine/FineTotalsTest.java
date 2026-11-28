package com.jaksim.fine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * data-model.md "누적 벌금, 공동 기금, 순위"의 누적 벌금·상한 도달·공동 기금 (US7 시나리오, FR-018, 헌법 IV).
 * 사람별 누적 벌금 = min(상한, 취소되지 않은 벌금의 합). 상한 도달 = 상한이 있고 합이 상한 이상.
 */
class FineTotalsTest {

	static final LocalDate DAY1 = LocalDate.of(2026, 11, 20);
	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 0, 0);

	/** 하루 1,000원 벌금을 n일 치 만든다. */
	private static List<Fine> fines(int days) {
		List<Fine> fines = new ArrayList<>();
		for (int i = 0; i < days; i++) {
			fines.add(new Fine(null, DAY1.plusDays(i), 1000, FineReason.MISSED, NOW));
		}
		return fines;
	}

	private static Fine cancelled(Fine fine) {
		fine.cancel(NOW.plusHours(1));
		return fine;
	}

	@Test
	void 벌금이_없으면_모두_0이고_상한에_닿지_않았다() {
		assertThat(FineTotals.of(List.of(), 5000)).isEqualTo(new FineTotals(0, 0, false));
		assertThat(FineTotals.of(List.of(), null)).isEqualTo(new FineTotals(0, 0, false));
	}

	@Test
	void 상한이_없으면_합_그대로이고_상한_도달이_아니다() {
		assertThat(FineTotals.of(fines(12), null)).isEqualTo(new FineTotals(12000, 12000, false));
	}

	@Test
	void 상한보다_적으면_합_그대로다() {
		assertThat(FineTotals.of(fines(4), 5000)).isEqualTo(new FineTotals(4000, 4000, false));
	}

	@Test
	void 합이_상한과_같으면_상한_도달이다() {
		assertThat(FineTotals.of(fines(5), 5000)).isEqualTo(new FineTotals(5000, 5000, true));
	}

	@Test
	void 합이_상한을_넘으면_누적_벌금은_상한에서_멈추고_상한_전의_합은_그대로_남는다() {
		assertThat(FineTotals.of(fines(8), 5000)).isEqualTo(new FineTotals(8000, 5000, true));
	}

	@Test
	void 상한이_하루_벌금으로_나누어떨어지지_않아도_상한에서_멈춘다() {
		assertThat(FineTotals.of(fines(3), 2500)).isEqualTo(new FineTotals(3000, 2500, true));
	}

	@Test
	void 취소된_벌금은_합에서_빠진다() {
		List<Fine> fines = fines(3);
		cancelled(fines.get(1));

		assertThat(FineTotals.of(fines, null)).isEqualTo(new FineTotals(2000, 2000, false));
	}

	@Test
	void 취소된_벌금이_빠져_상한_아래로_내려가면_상한_도달이_아니다() {
		List<Fine> fines = fines(5);
		cancelled(fines.get(0));

		assertThat(FineTotals.of(fines, 5000)).isEqualTo(new FineTotals(4000, 4000, false));
	}

	@Test
	void 모두_취소되면_0이다() {
		List<Fine> fines = fines(2);
		fines.forEach(FineTotalsTest::cancelled);

		assertThat(FineTotals.of(fines, 1000)).isEqualTo(new FineTotals(0, 0, false));
	}

	// Edge Case: 상한에 닿은 뒤 지난 날짜의 인증이 반려되면 벌금 기록은 남지만 누적 벌금은 늘지 않는다.
	@Test
	void 상한에_닿은_뒤_반려로_벌금_기록이_늘어도_누적_벌금은_상한_그대로다() {
		List<Fine> fines = fines(5);
		assertThat(FineTotals.of(fines, 5000)).isEqualTo(new FineTotals(5000, 5000, true));

		fines.add(new Fine(null, DAY1.minusDays(1), 1000, FineReason.REJECTED, NOW));

		assertThat(fines).hasSize(6);
		assertThat(FineTotals.of(fines, 5000)).isEqualTo(new FineTotals(6000, 5000, true));
	}

	@Test
	void 공동_기금은_사람별_상한을_적용한_누적_벌금의_합이다() {
		FineTotals capped = FineTotals.of(fines(8), 5000);
		FineTotals under = FineTotals.of(fines(2), 5000);
		FineTotals none = FineTotals.of(List.of(), 5000);

		assertThat(FineTotals.fund(List.of(capped, under, none))).isEqualTo(7000);
		assertThat(FineTotals.fund(List.of())).isZero();
	}

}
