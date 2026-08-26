import { useState } from 'react';

const MAX_BYTES = 5 * 1024 * 1024;
const MIN_JD_LENGTH = 50;

/**
 * The input form. Obvious problems are caught here so the user gets an instant answer,
 * but the backend validates everything again regardless - client-side checks are a
 * convenience, never the security boundary.
 */
export default function UploadForm({ onAnalyze, busy, hasResult, onReset }) {
  const [file, setFile] = useState(null);
  const [jobDescription, setJobDescription] = useState('');
  const [localError, setLocalError] = useState(null);

  function handleFileChange(event) {
    const selected = event.target.files?.[0] || null;
    setLocalError(null);

    if (selected && !selected.name.toLowerCase().endsWith('.pdf')) {
      setLocalError('Please choose a PDF file.');
      setFile(null);
      return;
    }
    if (selected && selected.size > MAX_BYTES) {
      setLocalError('That file is larger than 5MB. Please choose a smaller PDF.');
      setFile(null);
      return;
    }
    setFile(selected);
  }

  function handleSubmit(event) {
    event.preventDefault();

    if (!file) {
      setLocalError('Please choose a resume PDF.');
      return;
    }
    if (jobDescription.trim().length < MIN_JD_LENGTH) {
      setLocalError(
        `Please paste a fuller job description. At least ${MIN_JD_LENGTH} characters are needed.`,
      );
      return;
    }

    setLocalError(null);
    onAnalyze(file, jobDescription.trim());
  }

  const charCount = jobDescription.trim().length;

  return (
    <form className="card" onSubmit={handleSubmit}>
      <div className="field">
        <label htmlFor="resume">Resume PDF</label>
        <input
          id="resume"
          type="file"
          accept="application/pdf,.pdf"
          onChange={handleFileChange}
          disabled={busy}
        />
        {file && <p className="file-name">Selected: {file.name}</p>}
      </div>

      <div className="field">
        <label htmlFor="jd">Job description</label>
        <textarea
          id="jd"
          rows={10}
          placeholder="Paste the full job description here."
          value={jobDescription}
          onChange={(event) => setJobDescription(event.target.value)}
          disabled={busy}
        />
        <p className={`char-count ${charCount > 0 && charCount < MIN_JD_LENGTH ? 'short' : ''}`}>
          {charCount} characters
          {charCount > 0 && charCount < MIN_JD_LENGTH ? ` (at least ${MIN_JD_LENGTH} needed)` : ''}
        </p>
      </div>

      {localError && <p className="inline-error">{localError}</p>}

      <div className="actions">
        <button type="submit" className="primary" disabled={busy}>
          {busy ? 'Analysing…' : 'Analyze Match'}
        </button>
        {hasResult && !busy && (
          <button type="button" className="secondary" onClick={onReset}>
            Clear results
          </button>
        )}
      </div>
    </form>
  );
}
