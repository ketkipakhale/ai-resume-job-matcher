import { useState } from 'react';
import UploadForm from './components/UploadForm';
import ScoreCard from './components/ScoreCard';
import SkillLists from './components/SkillLists';
import Recommendations from './components/Recommendations';
import InterviewQuestions from './components/InterviewQuestions';
import {
  uploadResume,
  analyzeJob,
  runMatch,
  getRecommendations,
  getInterviewQuestions,
} from './api';

/**
 * The analysis runs as a sequence of backend calls. Each step is reported as it happens,
 * because the whole run involves several AI calls and can take twenty seconds or more.
 */
const STEPS = [
  'Extracting text from your PDF',
  'Analysing the job description',
  'Comparing your resume against the job',
  'Writing recommendations',
  'Preparing interview questions',
];

export default function App() {
  const [result, setResult] = useState(null);
  const [busy, setBusy] = useState(false);
  const [stepIndex, setStepIndex] = useState(-1);
  const [error, setError] = useState(null);

  async function handleAnalyze(file, jobDescription) {
    setBusy(true);
    setError(null);
    setResult(null);

    try {
      setStepIndex(0);
      const resume = await uploadResume(file);

      setStepIndex(1);
      const job = await analyzeJob(jobDescription);

      setStepIndex(2);
      const match = await runMatch(resume.resumeId, job.jobDescriptionId);

      // These two are independent of each other, so they run together.
      setStepIndex(3);
      const [recommendations, questions] = await Promise.all([
        getRecommendations(resume.resumeId, job.jobDescriptionId),
        getInterviewQuestions(job.jobDescriptionId),
      ]);

      setStepIndex(4);
      setResult({ resume, job, match, recommendations, questions });
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
      setStepIndex(-1);
    }
  }

  function handleReset() {
    setResult(null);
    setError(null);
  }

  return (
    <div className="page">
      <header className="header">
        <h1>AI Resume &amp; Job Matcher</h1>
        <p className="tagline">
          Upload a resume, paste a job description, and get an explainable match report.
        </p>
      </header>

      <main>
        <UploadForm onAnalyze={handleAnalyze} busy={busy} hasResult={Boolean(result)} onReset={handleReset} />

        {busy && (
          <section className="card progress" aria-live="polite">
            <div className="spinner" aria-hidden="true" />
            <div>
              <p className="progress-label">{STEPS[stepIndex] || 'Working'}</p>
              <p className="progress-note">
                This runs several AI calls and usually takes 15 to 30 seconds.
              </p>
            </div>
          </section>
        )}

        {error && (
          <section className="card error" role="alert">
            <h2>Something went wrong</h2>
            <p>{error.message}</p>
            {error.details.length > 0 && (
              <ul className="error-details">
                {error.details.map((detail) => (
                  <li key={detail}>{detail}</li>
                ))}
              </ul>
            )}
            {error.status === 502 && (
              <p className="hint">
                The AI service could not be reached, or it is rate limiting this key. Free
                API tiers allow only a few requests per minute, and one analysis makes
                several. Waiting a minute and trying again usually resolves it.
              </p>
            )}
          </section>
        )}

        {result && (
          <>
            <ScoreCard match={result.match} />
            <SkillLists match={result.match} />
            <Recommendations data={result.recommendations} />
            <InterviewQuestions data={result.questions} />
          </>
        )}
      </main>

      <footer className="footer">
        <p>
          The AI Job Match Score is calculated by this application from AI-extracted skills and
          embeddings. It is not an ATS score and does not predict any employer&apos;s screening
          software.
        </p>
      </footer>
    </div>
  );
}
