package com.jaksim.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Swagger 문서(/api/v3/api-docs)가 contracts/api.md의 약속을 설명하는지 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiDocsTest {

	@Autowired
	MockMvc mockMvc;

	@Test
	void 초대_코드_참여는_앞뒤_공백을_없애고_대문자로_바꿔서_찾는다고_설명한다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/groups/join'].post.description",
					containsString("앞뒤 공백을 없애고 대문자로 바꿔서 찾는다")))
			.andExpect(jsonPath("$.components.schemas.JoinGroupRequest.properties.inviteCode.description",
					containsString("앞뒤 공백을 없애고 대문자로 바꿔서 찾는다")));
	}

	@Test
	void 실시간_알림_API가_한국어_설명과_함께_문서에_나온다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/events'].get.summary").value("그룹 알림 받기(SSE)"))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/events'].get.description",
					containsString("retry: 2000")))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/events'].get.description",
					containsString("커밋된 뒤 `event: changed`")))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/events'].get.description", containsString(": ping")))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/events'].get.responses['200'].content['text/event-stream']",
					notNullValue()))
			.andExpect(jsonPath("$.tags[?(@.name == '실시간 알림')].description", notNullValue()));
	}

	@Test
	void 폰_화면_API가_한국어_설명과_함께_문서에_나온다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/today'].get.summary").value("오늘 화면"))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/certifications'].post.requestBody.content['multipart/form-data']",
					notNullValue()))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/certifications'].post.description",
					containsString("ALREADY_CERTIFIED")))
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/photo'].get.summary").value("인증 사진 받기"))
			.andExpect(jsonPath("$.components.schemas.Certification.properties.photoUrl.example")
				.value("/api/certifications/12/photo"))
			.andExpect(jsonPath("$.components.schemas.Today.properties.myTotalFine.description",
					containsString("누적 벌금")));
	}

	@Test
	void 반려_API가_한국어_설명과_오류_코드와_함께_문서에_나온다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/reject'].post.summary").value("인증 반려하기"))
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/reject'].post.description",
					containsString("CANNOT_REJECT_OWN")))
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/reject'].post.description",
					containsString("ALREADY_REJECTED")))
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/reject'].post.description",
					containsString("OUT_OF_PERIOD")))
			.andExpect(jsonPath("$.paths['/api/certifications/{certId}/photo'].get.description",
					containsString("반려된 사진은 올린 본인과 방장만")))
			.andExpect(jsonPath("$.components.schemas.BoardDay.properties.canReject.description",
					containsString("반려")))
			.andExpect(jsonPath("$.components.schemas.Rejection.properties.rejectedAt.example").exists());
	}

	@Test
	void 면제_API_네_주소가_한국어_설명과_오류_코드와_함께_문서에_나온다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/exemptions'].get.summary").value("면제 신청 목록"))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/exemptions'].post.summary").value("면제 신청하기"))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/exemptions'].post.description",
					containsString("ALREADY_REQUESTED")))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/exemptions'].post.description",
					containsString("ALREADY_CERTIFIED")))
			.andExpect(jsonPath("$.paths['/api/groups/{groupId}/exemptions'].post.description",
					containsString("지난 날짜는 면제를 신청할 수 없어요.")))
			.andExpect(jsonPath("$.paths['/api/exemptions/{exemptionId}/approve'].post.summary").value("면제 승인하기"))
			.andExpect(jsonPath("$.paths['/api/exemptions/{exemptionId}/approve'].post.description",
					containsString("ALREADY_DECIDED")))
			.andExpect(jsonPath("$.paths['/api/exemptions/{exemptionId}/reject'].post.summary").value("면제 거절하기"))
			.andExpect(jsonPath("$.components.schemas.Exemption.properties.status.description",
					containsString("REJECTED로 내려 준다")))
			.andExpect(jsonPath("$.components.schemas.CreateExemptionRequest.properties.reason.example")
				.value("병원 진료"));
	}

}
