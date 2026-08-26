function bandFor(score) {
  if (score >= 75) return 'strong';
  if (score >= 50) return 'moderate';
  return 'weak';
}

function ScoreBar({ label, value, weight }) {
  return (
    <div className="score-row">
      <div className="score-row-head">
        <span className="score-label">{label}</span>
        <span className="score-value">{Math.round(value)}%</span>
      </div>
      <div className="bar" role="img" aria-label={`${label}: ${Math.round(value)} percent`}>
        <div className={`bar-fill ${bandFor(value)}`} style={{ width: `${Math.max(value, 1)}%` }} />
      </div>
      <span className="score-weight">{Math.round(weight * 100)}% of the final score</span>
    </div>
  );
}

/**
 * The headline score plus its three components.
 *
 * The breakdown is shown rather than hidden: the raw cosine similarity, the counts each
 * percentage came from, and the arithmetic in full. The number is meant to be checkable,
 * not taken on trust.
 */
export default function ScoreCard({ match }) {
  const { breakdown } = match;

  return (
    <section className="card">
      <div className={`headline ${bandFor(match.finalScore)}`}>
        <p className="headline-label">AI Job Match Score</p>
        <p className="headline-score">{Math.round(match.finalScore)}%</p>
      </div>

      <div className="scores">
        <ScoreBar
          label="Semantic similarity"
          value={match.semanticScore}
          weight={breakdown.semanticWeight}
        />
        <ScoreBar
          label="Required skill match"
          value={match.skillScore}
          weight={breakdown.skillWeight}
        />
        <ScoreBar
          label="Keyword match"
          value={match.keywordScore}
          weight={breakdown.keywordWeight}
        />
      </div>

      <details className="breakdown">
        <summary>How this score was calculated</summary>
        <p className="formula">{breakdown.formula}</p>
        <ul>
          <li>
            Semantic similarity comes from comparing embeddings of the two documents. The raw
            cosine similarity was <strong>{breakdown.rawCosineSimilarity.toFixed(4)}</strong>,
            rescaled so that {breakdown.cosineFloor} maps to 0% and 1.0 maps to 100%.
          </li>
          <li>
            Required skills: <strong>{breakdown.requiredSkillsMatched}</strong> of{' '}
            <strong>{breakdown.requiredSkillsTotal}</strong> found in your resume.
          </li>
          <li>
            Keywords: <strong>{breakdown.keywordsMatched}</strong> of{' '}
            <strong>{breakdown.keywordsTotal}</strong> found in your resume.
          </li>
        </ul>
        <p className="hint">
          Every number above is computed by the backend in Java. The AI reads the documents; it
          is never asked to grade you.
        </p>
      </details>
    </section>
  );
}
