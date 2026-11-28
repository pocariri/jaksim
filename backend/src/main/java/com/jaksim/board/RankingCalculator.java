package com.jaksim.board;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 현황판의 순위(FR-017, data-model.md "누적 벌금, 공동 기금, 순위"). DB를 읽지 않는 순수 계산이다.
 * 인정된 인증이 있는 날 수가 많은 순 → 누적 벌금이 적은 순 → 먼저 참여한 순.
 * 참여 시각까지 같으면 구성원 자격 id가 작은 순으로 두어 결과가 늘 같게 한다. 순위 번호는 1부터 차례로 붙인다.
 */
public final class RankingCalculator {

	private static final Comparator<Candidate> ORDER = Comparator
		.comparingInt(Candidate::certifiedDays).reversed()
		.thenComparingInt(Candidate::totalFine)
		.thenComparing(Candidate::joinedAt)
		.thenComparing(Candidate::membershipId);

	private RankingCalculator() {
	}

	public static List<Ranked> rank(List<Candidate> candidates) {
		List<Candidate> sorted = candidates.stream().sorted(ORDER).toList();
		return IntStream.range(0, sorted.size()).mapToObj(i -> new Ranked(i + 1, sorted.get(i))).toList();
	}

	/**
	 * 순위에 올릴 구성원 한 사람.
	 *
	 * @param certifiedDays 인정된(APPROVED) 인증이 있는 날 수. 반려된 인증과 면제된 날은 세지 않는다
	 * @param totalFine 누적 벌금(상한 적용 뒤)
	 * @param joinedAt 참여한 시각
	 */
	public record Candidate(Long membershipId, String displayName, int certifiedDays, int totalFine,
			LocalDateTime joinedAt) {
	}

	public record Ranked(int rank, Candidate candidate) {
	}

}
