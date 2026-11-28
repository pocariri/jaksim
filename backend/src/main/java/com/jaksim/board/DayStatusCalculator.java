package com.jaksim.board;

import java.time.LocalDate;

/**
 * data-model.md "날짜 한 칸의 상태"를 계산하는 순수 함수. DB를 읽지 않고, 필요한 사실은 모두 인자로 받는다.
 * 현황판과 폰 화면이 함께 쓴다.
 */
public final class DayStatusCalculator {

	private DayStatusCalculator() {
	}

	/**
	 * 표의 위에서부터 먼저 맞는 상태를 돌려준다.
	 *
	 * @param date 칸의 날짜
	 * @param today 오늘(한국 시간)
	 * @param fineStartDate 벌금 대상 시작일({@link #fineStartDate})
	 * @param approvedCertification 그날 APPROVED 인증이 있는가
	 * @param approvedExemption 그날 APPROVED 면제가 있는가 (면제 기능(US8) 전까지는 항상 거짓)
	 * @param rejectedCertification 그날 REJECTED 인증이 있는가
	 */
	public static DayStatus calculate(LocalDate date, LocalDate today, LocalDate fineStartDate,
			boolean approvedCertification, boolean approvedExemption, boolean rejectedCertification) {
		if (date.isBefore(fineStartDate)) {
			return DayStatus.NOT_APPLICABLE;
		}
		if (date.isAfter(today)) {
			return approvedExemption ? DayStatus.EXEMPT : DayStatus.FUTURE;
		}
		if (approvedCertification) {
			return DayStatus.CERTIFIED;
		}
		if (approvedExemption) {
			return DayStatus.EXEMPT;
		}
		if (rejectedCertification) {
			return DayStatus.REJECTED;
		}
		return DayStatus.MISSED;
	}

	/** 벌금 대상 시작일 = max(그룹 시작일, 참여한 날). */
	public static LocalDate fineStartDate(LocalDate groupStartDate, LocalDate joinedDate) {
		return joinedDate.isAfter(groupStartDate) ? joinedDate : groupStartDate;
	}

}
