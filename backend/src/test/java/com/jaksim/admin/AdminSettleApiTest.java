package com.jaksim.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.fine.FineRepository;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 운영자 정산 API (contracts/api.md "운영자", FR-038, quickstart 9·9-1).
 * 오늘 = 2026-11-26. 그룹 기간 11-20 ~ 11-26, 하루 벌금 1,000원, 구성원 1명(인증 없음).
 */
@SpringBootTest(properties = { "jaksim.admin-key=" + AdminSettleApiTest.KEY })
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class AdminSettleApiTest {

	static final String KEY = "test-admin-key";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	MutableClock clock;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	CertificationRepository certificationRepository;

	@Autowired
	FineRepository fineRepository;

	@BeforeEach
	void setUp() {
		clock.setToday(TestClockConfig.TODAY);
		LocalDateTime created = LocalDateTime.of(2026, 11, 19, 10, 0);
		User owner = userRepository.save(new User("owner01", "$2a$hash", "방장", created));
		BetGroup group = betGroupRepository.save(new BetGroup("매일 운동", LocalDate.of(2026, 11, 20),
				LocalDate.of(2026, 11, 26), 1000, null, "ABCD1234", owner, created));
		membershipRepository.save(new Membership(group, owner, MemberRole.OWNER, created, created.toLocalDate()));
	}

	@AfterEach
	void cleanUp() {
		fineRepository.deleteAllInBatch();
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private ResultActions settle(String date) throws Exception {
		return mockMvc.perform(post("/api/admin/settle").param("date", date).header("X-Admin-Key", KEY));
	}

	@Test
	void 지난_날짜까지_정산하고_결과를_준다() throws Exception {
		settle("2026-11-23")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.settledThrough").value("2026-11-23"))
			.andExpect(jsonPath("$.groups").value(1))
			.andExpect(jsonPath("$.finesCreated").value(4))
			.andExpect(jsonPath("$.finesCancelled").value(0));
	}

	// quickstart 9: 두 번째 실행에서 새 벌금이 0건이다.
	@Test
	void 같은_날짜로_두_번_부르면_두_번째에는_새_벌금이_없다() throws Exception {
		settle("2026-11-23").andExpect(jsonPath("$.finesCreated").value(4));

		settle("2026-11-23")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.groups").value(0))
			.andExpect(jsonPath("$.finesCreated").value(0))
			.andExpect(jsonPath("$.finesCancelled").value(0));
		org.assertj.core.api.Assertions.assertThat(fineRepository.count()).isEqualTo(4);
	}

	// quickstart 9-1.
	@Test
	void 오늘이나_앞날을_주면_400_SETTLE_DATE_NOT_PAST다() throws Exception {
		settle("2026-11-26").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("SETTLE_DATE_NOT_PAST"))
			.andExpect(jsonPath("$.message").isString());
		settle("2026-12-01").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("SETTLE_DATE_NOT_PAST"));
		org.assertj.core.api.Assertions.assertThat(fineRepository.count()).isZero();
	}

	@Test
	void 날짜가_없거나_형식이_틀리면_400이다() throws Exception {
		mockMvc.perform(post("/api/admin/settle").header("X-Admin-Key", KEY))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		settle("2026/11/23").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 운영자_키가_없으면_403이다() throws Exception {
		mockMvc.perform(post("/api/admin/settle").param("date", "2026-11-23")).andExpect(status().isForbidden());
		org.assertj.core.api.Assertions.assertThat(fineRepository.count()).isZero();
	}

}
