package com.jaksim.board;

/** contracts/api.md의 DayStatus. 구성원 한 사람의 날짜 한 칸의 상태. */
public enum DayStatus {

	/** 인증 */
	CERTIFIED,
	/** 미인증 */
	MISSED,
	/** 반려 */
	REJECTED,
	/** 면제 */
	EXEMPT,
	/** 대상 아님(벌금 대상 시작일 전) */
	NOT_APPLICABLE,
	/** 아직 오지 않은 날 */
	FUTURE

}
