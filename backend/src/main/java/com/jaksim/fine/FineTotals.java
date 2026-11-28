package com.jaksim.fine;

import java.util.Collection;

/**
 * 한 사람의 누적 벌금(data-model.md "누적 벌금, 공동 기금, 순위"). DB를 읽지 않는 순수 계산이다.
 *
 * @param rawFine 취소되지 않은 벌금의 합(상한 적용 전)
 * @param totalFine 누적 벌금 = min(상한, rawFine). 상한이 없으면 rawFine
 * @param capReached 상한이 있고 rawFine이 상한 이상인가
 */
public record FineTotals(int rawFine, int totalFine, boolean capReached) {

	/** 한 사람의 벌금 기록(취소 포함)과 그룹의 상한(없으면 null)으로 계산한다. */
	public static FineTotals of(Collection<Fine> fines, Integer fineCap) {
		int raw = fines.stream().filter(f -> !f.isCancelled()).mapToInt(Fine::getAmount).sum();
		if (fineCap == null) {
			return new FineTotals(raw, raw, false);
		}
		return new FineTotals(raw, Math.min(raw, fineCap), raw >= fineCap);
	}

	/** 공동 기금 = 사람별 누적 벌금(상한 적용 뒤)의 합. */
	public static int fund(Collection<FineTotals> totals) {
		return totals.stream().mapToInt(FineTotals::totalFine).sum();
	}

}
