package com.apptive.backend.domain.recording.service;

import java.time.Clock;
import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.common.exception.BusinessException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.recording.dto.RecordingStatusResponse;
import com.apptive.backend.domain.recording.entity.ProcessingStatus;
import com.apptive.backend.domain.recording.entity.Recording;
import com.apptive.backend.domain.recording.repository.RecordingRepository;
import com.apptive.backend.domain.user.entity.Role;

import lombok.RequiredArgsConstructor;

@Transactional(readOnly = true)
@RequiredArgsConstructor
@Service
public class RecordingStatusService {

	private final RecordingRepository recordingRepository;
	private final Clock clock;

	public RecordingStatusResponse get(String recordingId, AuthenticatedUser authenticatedUser) {
		if (authenticatedUser.role() != Role.PARENT) {
			throw new BusinessException(ErrorCode.ROLE_NOT_ALLOWED);
		}
		Recording recording = find(recordingId);
		if (!recording.getAssignment().belongsToParent(authenticatedUser.userId())) {
			throw new BusinessException(ErrorCode.PAIR_ACCESS_DENIED);
		}
		if (recording.isDeleted())
			throw new BusinessException(ErrorCode.RECORDING_NOT_FOUND);
		return toResponse(recording);
	}

	@Transactional
	public boolean markSttProcessing(String recordingId, String version) {
		Recording recording = findForUpdate(recordingId);
		if (!isCurrent(recording, version) || recording.getProcessingStatus() != ProcessingStatus.UPLOADED) {
			return false;
		}
		recording.markSttProcessing(now());
		return true;
	}

	public RecordingProcessingSource findProcessingSource(String recordingId, String version) {
		Recording recording = find(recordingId);
		if (!isCurrent(recording, version)) {
			return null;
		}
		return new RecordingProcessingSource(recording.getObjectKey(), recording.getOriginalFilename(),
		    recording.getContentType());
	}

	@Transactional
	public boolean markSttDone(String recordingId, String version, String sttText) {
		Recording recording = findForUpdate(recordingId);
		if (!isCurrent(recording, version)) {
			return false;
		}
		recording.markSttDone(sttText, now());
		return true;
	}

	@Transactional
	public boolean markLlmProcessing(String recordingId, String version) {
		Recording recording = findForUpdate(recordingId);
		if (!isCurrent(recording, version)) {
			return false;
		}
		recording.markLlmProcessing(now());
		return true;
	}

	@Transactional
	public boolean markReady(String recordingId, String version, String summaryText) {
		Recording recording = findForUpdate(recordingId);
		if (!isCurrent(recording, version)) {
			return false;
		}
		recording.markReady(summaryText, now());
		return true;
	}

	@Transactional
	public void markFailed(String recordingId, String version, String failedStage, String failureCode) {
		Recording recording = findForUpdate(recordingId);
		if (!isCurrent(recording, version)) {
			return;
		}
		recording.markFailed(failedStage, failureCode, "음성 정리는 실패했지만 원본 녹음은 안전하게 저장되었습니다.", now());
	}

	private Recording find(String recordingId) {
		return recordingRepository.findById(recordingId)
		    .orElseThrow(() -> new BusinessException(ErrorCode.RECORDING_NOT_FOUND));
	}

	private Recording findForUpdate(String recordingId) {
		return recordingRepository.findByIdForUpdate(recordingId)
		    .orElseThrow(() -> new BusinessException(ErrorCode.RECORDING_NOT_FOUND));
	}

	private boolean isCurrent(Recording recording, String version) {
		return version != null && version.equals(recording.getProcessingVersion());
	}

	private OffsetDateTime now() {
		return OffsetDateTime.now(clock);
	}

	private RecordingStatusResponse toResponse(Recording recording) {
		return new RecordingStatusResponse(recording.getId(), recording.getAssignment().getId(),
		    recording.getProcessingStatus(), recording.getSttText(), recording.getSummaryText(),
		    recording.getFailedStage(), recording.getFailureCode(), recording.getProcessingNotice(),
		    recording.getUpdatedAt());
	}
}
