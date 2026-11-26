package com.jaksim.group;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GroupPhaseTest {

	static final LocalDate START = LocalDate.of(2026, 12, 1);
	static final LocalDate END = LocalDate.of(2026, 12, 14);

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({
			"2026-11-30, UPCOMING", // 시작 전날
			"2026-12-01, ACTIVE",   // 시작일
			"2026-12-14, ACTIVE",   // 종료일
			"2026-12-15, GRACE",    // 종료 다음 날
			"2026-12-16, CLOSED",   // 그 뒤
	})
	void 오늘_날짜에_따라_네_단계_가운데_하나다(LocalDate today, GroupPhase expected) {
		assertThat(GroupPhase.of(START, END, today)).isEqualTo(expected);
	}

	@ParameterizedTest(name = "하루짜리 그룹, {0} → {1}")
	@CsvSource({ "2026-11-30, UPCOMING", "2026-12-01, ACTIVE", "2026-12-02, GRACE", "2026-12-03, CLOSED" })
	void 시작일과_종료일이_같은_그룹도_맞게_나온다(LocalDate today, GroupPhase expected) {
		assertThat(GroupPhase.of(START, START, today)).isEqualTo(expected);
	}

}
