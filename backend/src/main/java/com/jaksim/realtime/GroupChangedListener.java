package com.jaksim.realtime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 커밋 뒤 알림(data-model.md "잠금 규칙" ⑤). 트랜잭션이 커밋된 뒤에만 changed를 보낸다. 롤백되면 아무것도 하지 않는다.
 * 커밋 전에 보내면 화면이 옛 데이터를 불러오기 때문이다(contracts/api.md).
 * 트랜잭션 밖에서 발행한 이벤트는 버린다(fallbackExecution 기본값 false). 발행은 모두 트랜잭션 안에서 한다.
 * GroupEventHub.publishChanged는 전송을 일꾼 스레드에 맡기고 바로 돌아오므로, 여기서 요청이나 DB 연결이 기다리지 않는다.
 */
@Component
public class GroupChangedListener {

	private final GroupEventHub hub;

	public GroupChangedListener(GroupEventHub hub) {
		this.hub = hub;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onGroupChanged(GroupChangedEvent event) {
		hub.publishChanged(event.groupId());
	}

}
