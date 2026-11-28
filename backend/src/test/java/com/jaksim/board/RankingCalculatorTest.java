package com.jaksim.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.jaksim.board.RankingCalculator.Candidate;
import com.jaksim.board.RankingCalculator.Ranked;

/**
 * 순위(spec.md US3 시나리오 2, FR-017, data-model.md "누적 벌금, 공동 기금, 순위").
 * 인정된 인증이 있는 날 수가 많은 순 → 누적 벌금이 적은 순 → 먼저 참여한 순.
 */
class RankingCalculatorTest {

	static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 13, 9, 0);

	private static Candidate candidate(long id, String name, int certifiedDays, int totalFine, int joinedMinutes) {
		return new Candidate(id, name, certifiedDays, totalFine, T0.plusMinutes(joinedMinutes));
	}

	private static List<String> names(List<Ranked> ranking) {
		return ranking.stream().map(r -> r.candidate().displayName()).toList();
	}

	@Test
	void 인증한_날_수가_많은_사람이_위에_온다() {
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(1, "가", 3, 0, 0),
				candidate(2, "나", 10, 0, 1),
				candidate(3, "다", 7, 0, 2)));

		assertThat(names(ranking)).containsExactly("나", "다", "가");
		assertThat(ranking).extracting(Ranked::rank).containsExactly(1, 2, 3);
	}

	// US3 시나리오 2: 같으면 누적 벌금이 적은 사람이 위.
	@Test
	void 인증한_날_수가_같으면_누적_벌금이_적은_사람이_위에_온다() {
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(1, "가", 5, 3000, 0),
				candidate(2, "나", 5, 1000, 1),
				candidate(3, "다", 6, 9000, 2)));

		assertThat(names(ranking)).containsExactly("다", "나", "가");
	}

	// FR-017: 그것도 같으면 먼저 참여한 사람이 위.
	@Test
	void 인증한_날_수와_누적_벌금이_같으면_먼저_참여한_사람이_위에_온다() {
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(1, "늦게", 5, 1000, 30),
				candidate(2, "일찍", 5, 1000, 10),
				candidate(3, "중간", 5, 1000, 20)));

		assertThat(names(ranking)).containsExactly("일찍", "중간", "늦게");
		assertThat(ranking).extracting(Ranked::rank).containsExactly(1, 2, 3);
	}

	@Test
	void 순위는_인증한_날_수를_먼저_보고_누적_벌금은_그다음에_본다() {
		// 벌금이 많아도 인증한 날이 많으면 위다.
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(1, "벌금적음", 4, 0, 0),
				candidate(2, "인증많음", 5, 5000, 1)));

		assertThat(names(ranking)).containsExactly("인증많음", "벌금적음");
	}

	@Test
	void 참여_시각까지_같으면_구성원_자격_id가_작은_사람이_위에_와서_결과가_늘_같다() {
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(7, "나중id", 5, 1000, 0),
				candidate(3, "먼저id", 5, 1000, 0)));

		assertThat(names(ranking)).containsExactly("먼저id", "나중id");
	}

	@Test
	void 세_단계_정렬을_한꺼번에_적용한다() {
		List<Ranked> ranking = RankingCalculator.rank(List.of(
				candidate(1, "4일-벌금0-늦게", 4, 0, 50),
				candidate(2, "5일-벌금2000", 5, 2000, 0),
				candidate(3, "5일-벌금1000-늦게", 5, 1000, 40),
				candidate(4, "5일-벌금1000-일찍", 5, 1000, 10),
				candidate(5, "4일-벌금0-일찍", 4, 0, 5)));

		assertThat(names(ranking)).containsExactly("5일-벌금1000-일찍", "5일-벌금1000-늦게", "5일-벌금2000",
				"4일-벌금0-일찍", "4일-벌금0-늦게");
		assertThat(ranking).extracting(Ranked::rank).containsExactly(1, 2, 3, 4, 5);
	}

	@Test
	void 구성원이_없으면_빈_순위다() {
		assertThat(RankingCalculator.rank(List.of())).isEmpty();
	}

	@Test
	void 받은_목록을_바꾸지_않는다() {
		List<Candidate> input = List.of(candidate(1, "가", 1, 0, 0), candidate(2, "나", 2, 0, 1));

		RankingCalculator.rank(input);

		assertThat(input).extracting(Candidate::displayName).containsExactly("가", "나");
	}

}
