package com.jaksim.certification;

/** 디스크에 저장한 사진. fileName은 저장 폴더 안의 무작위 이름, contentType은 앞부분 바이트로 판별한 형식. */
public record StoredPhoto(String fileName, String contentType) {
}
