import { useState } from 'react';
import type { RealtimeClientConfig } from '../api/types';
import { Modal } from './UiStates';

export function InterviewConsentModal({
  open,
  voiceEnabled,
  realtimeConfig,
  submitting,
  onCancel,
  onConfirm,
}: {
  open: boolean;
  voiceEnabled: boolean;
  realtimeConfig: RealtimeClientConfig;
  submitting: boolean;
  onCancel: () => void;
  onConfirm: (payload: {
    consentVersion: string;
    aiEvaluationAccepted: boolean;
    voiceRecordingAccepted: boolean;
    browserSpeechDisclosureAccepted: boolean;
  }) => void;
}) {
  const [aiOk, setAiOk] = useState(false);
  const [voiceOk, setVoiceOk] = useState(false);
  const [vendorOk, setVendorOk] = useState(false);

  const canProceed = aiOk && (!voiceEnabled || (voiceOk && vendorOk));

  return (
    <Modal open={open} title="Before we start — Privacy & Consent" onClose={onCancel}>
      <div className="stack">
        <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)' }}>
          Please review and accept before your microphone or evaluation session starts.
        </p>

        {voiceEnabled && (
          <div className="banner banner-warning" style={{ alignItems: 'flex-start' }}>
            <div style={{ fontSize: 13.5, lineHeight: 1.5 }}>
              <strong>Browser speech recognition disclosure:</strong>{' '}
              {realtimeConfig.browserSpeechDisclosure}
            </div>
          </div>
        )}

        <div className="banner banner-info" style={{ fontSize: 13.5 }}>
          <span>
            <strong>Camera privacy:</strong> Optional camera preview runs strictly locally in your browser.
            No video is ever recorded, uploaded, or stored.
          </span>
        </div>

        <label className="checkbox-row">
          <input type="checkbox" checked={aiOk} onChange={(e) => setAiOk(e.target.checked)} />
          <span>I agree to have my interview answers evaluated to generate scores and improvement tips.</span>
        </label>

        {voiceEnabled && (
          <>
            <label className="checkbox-row">
              <input type="checkbox" checked={voiceOk} onChange={(e) => setVoiceOk(e.target.checked)} />
              <span>I consent to enabling my microphone for live voice answers (text input remains available).</span>
            </label>
            <label className="checkbox-row">
              <input type="checkbox" checked={vendorOk} onChange={(e) => setVendorOk(e.target.checked)} />
              <span>
                I understand that <strong>browser speech recognition may send audio to my browser vendor</strong>
                {' '}(e.g., Google, Apple, or Microsoft) to transcribe speech.
              </span>
            </label>
          </>
        )}

        <div className="row" style={{ justifyContent: 'flex-end', marginTop: 8 }}>
          <button type="button" className="btn btn-secondary" onClick={onCancel} disabled={submitting}>
            Cancel
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={!canProceed || submitting}
            onClick={() =>
              onConfirm({
                consentVersion: 'v1',
                aiEvaluationAccepted: aiOk,
                voiceRecordingAccepted: voiceEnabled ? voiceOk : false,
                browserSpeechDisclosureAccepted: voiceEnabled ? vendorOk : false,
              })
            }
          >
            {submitting ? 'Starting…' : 'I Agree & Start Interview'}
          </button>
        </div>
      </div>
    </Modal>
  );
}
