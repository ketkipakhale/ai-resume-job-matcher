const TYPE_LABELS = {
  HIGHLIGHT_EXISTING: 'Highlight existing experience',
  SKILL_TO_LEARN: 'Skill to learn',
};

/**
 * Recommendations are shown with their type badge rather than as a flat list.
 *
 * The distinction is the point: "present this better" applies to experience you already
 * have, while "learn this" is a gap. Nothing here suggests adding a skill you do not have
 * to your resume.
 */
export default function Recommendations({ data }) {
  const recommendations = data.recommendations || [];

  return (
    <section className="card">
      <h2>AI recommendations</h2>
      <p className="group-note">
        Advice based on the analysis above. Recommendations never suggest claiming a skill you do
        not have.
      </p>

      {recommendations.length === 0 ? (
        <p className="empty">No recommendations were returned.</p>
      ) : (
        <ol className="recommendations">
          {recommendations.map((item, index) => (
            <li key={`${item.type}-${index}`}>
              <span className={`badge ${item.type === 'HIGHLIGHT_EXISTING' ? 'highlight' : 'learn'}`}>
                {TYPE_LABELS[item.type] || item.type}
              </span>
              <p className="recommendation-text">{item.recommendation}</p>
              {item.rationale && <p className="rationale">{item.rationale}</p>}
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
