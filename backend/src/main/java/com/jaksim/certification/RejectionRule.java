package com.jaksim.certification;

import java.time.LocalDate;

import com.jaksim.group.BetGroup;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;

/**
 * 반려 규칙(FR-010, FR-028, FR-031, data-model.md "할 수 있는 시기"). 반려 API의 검사, Certification.canReject,
 * 현황판 days[].canReject, 반려된 사진 읽기 권한이 모두 이것을 쓴다. DB를 읽지 않는 순수 계산이다.
 */
public final class RejectionRule {

	private RejectionRule() {
	}

	/**
	 * 지금 보는 사람이 이 인증을 반려할 수 있는가: 보는 사람이 방장이고, 남이 올린 인증이며, 아직 인정(APPROVED) 상태이고,
	 * 오늘이 반려할 수 있는 기간(시작일 ~ 종료 다음 날) 안이다.
	 *
	 * @param viewer 보는 사람의 구성원 자격(같은 그룹)
	 * @param uploaderMembershipId 인증을 올린 사람의 구성원 자격 id
	 */
	public static boolean canReject(Membership viewer, BetGroup group, Long uploaderMembershipId,
			CertificationStatus status, LocalDate today) {
		return viewer.getRole() == MemberRole.OWNER && !viewer.getId().equals(uploaderMembershipId)
				&& status == CertificationStatus.APPROVED && withinPeriod(group, today);
	}

	public static boolean canReject(Membership viewer, BetGroup group, Certification certification,
			LocalDate today) {
		return canReject(viewer, group, certification.getMembership().getId(), certification.getStatus(), today);
	}

	/** 반려할 수 있는 기간: 그룹 시작일 ~ 종료 다음 날 끝(한국 시간 23:59). */
	public static boolean withinPeriod(BetGroup group, LocalDate today) {
		return !today.isBefore(group.getStartDate()) && !today.isAfter(group.getEndDate().plusDays(1));
	}

	/** 사진을 볼 수 있는가(같은 그룹 구성원이라는 전제). 반려된 사진은 올린 본인과 방장만 본다. */
	public static boolean canViewPhoto(Membership viewer, Certification certification) {
		return certification.getStatus() == CertificationStatus.APPROVED
				|| viewer.getId().equals(certification.getMembership().getId())
				|| viewer.getRole() == MemberRole.OWNER;
	}

}
