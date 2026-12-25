import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { InterviewConsentModal } from './InterviewConsentModal';

const realtimeConfig = {
  provider: 'mock',
  sessionId: 's-1',
  mode: 'BROWSER_SPEECH_WITH_TEXT_FALLBACK',
  capabilities: {
    serverRealtimeAudio: false,
    browserWebSpeech: true,
    optionalLocalCameraPreview: true,
    storesVideo: false,
    requiresBrowserSpeechVendorDisclosure: true,
  },
  cameraStoragePolicy: 'NO_VIDEO_STORED',
  browserSpeechDisclosure: "Browser speech recognition may send your microphone audio to your browser vendor's servers.",
};

describe('InterviewConsentModal', () => {
  it('shows browser vendor speech disclosure and gates confirmation until all checkboxes are checked', async () => {
    const onConfirm = vi.fn();
    render(
      <InterviewConsentModal
        open
        voiceEnabled
        realtimeConfig={realtimeConfig}
        submitting={false}
        onCancel={vi.fn()}
        onConfirm={onConfirm}
      />,
    );

    expect(screen.getByText(/browser vendor's servers/i)).toBeInTheDocument();
    expect(screen.getByText(/no video is ever recorded/i)).toBeInTheDocument();

    const confirmBtn = screen.getByRole('button', { name: /i agree & start interview/i });
    expect(confirmBtn).toBeDisabled();

    const boxes = screen.getAllByRole('checkbox');
    expect(boxes).toHaveLength(3);

    await userEvent.click(boxes[0]);
    expect(confirmBtn).toBeDisabled();
    await userEvent.click(boxes[1]);
    expect(confirmBtn).toBeDisabled();
    await userEvent.click(boxes[2]);
    expect(confirmBtn).toBeEnabled();

    await userEvent.click(confirmBtn);
    expect(onConfirm).toHaveBeenCalledWith({
      consentVersion: 'v1',
      aiEvaluationAccepted: true,
      voiceRecordingAccepted: true,
      browserSpeechDisclosureAccepted: true,
    });
  });
});
