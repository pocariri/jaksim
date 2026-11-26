package com.jaksim.group;

import java.time.LocalDate;

/** contracts/api.md의 phase. */
public enum GroupPhase {

	/** 시작 전 */
	UPCOMING,
	/** 기간 중 */
	ACTIVE,
	/** 종료 다음 날. 반려·면제 처리만 가능 */
	GRACE,
	/** 끝남 */
	CLOSED;

	public static GroupPhase of(LocalDate startDate, LocalDate endDate, LocalDate today) {
		if (today.isBefore(startDate)) {
			return UPCOMING;
		}
		if (!today.isAfter(endDate)) {
			return ACTIVE;
		}
		if (today.equals(endDate.plusDays(1))) {
			return GRACE;
		}
		return CLOSED;
	}

}
