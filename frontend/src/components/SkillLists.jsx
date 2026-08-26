function SkillGroup({ title, items, variant, note, emptyMessage }) {
  return (
    <div className="skill-group">
      <h3>{title}</h3>
      {note && <p className="group-note">{note}</p>}
      {items.length === 0 ? (
        <p className="empty">{emptyMessage}</p>
      ) : (
        <ul className={`skill-list ${variant}`}>
          {items.map((item) => (
            <li key={item}>
              <span className="marker" aria-hidden="true">
                {variant === 'matched' ? '✓' : '✗'}
              </span>
              {item}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export default function SkillLists({ match }) {
  return (
    <section className="card">
      <h2>Skills</h2>

      <div className="skill-columns">
        <SkillGroup
          title="Matching skills"
          items={match.matchingSkills}
          variant="matched"
          note="Skills the job asks for that your resume evidences."
          emptyMessage="No skills from this job description were found in your resume."
        />

        <SkillGroup
          title="Missing required skills"
          items={match.missingRequiredSkills}
          variant="missing"
          note="These count towards your skill score."
          emptyMessage="None. Your resume covers every required skill."
        />

        <SkillGroup
          title="Missing preferred skills"
          items={match.missingPreferredSkills}
          variant="missing"
          note="Nice to have. These do not affect your score."
          emptyMessage="None."
        />
      </div>

      <div className="keywords">
        <SkillGroup
          title="Important missing keywords"
          items={match.missingKeywords}
          variant="missing"
          note="Terms from the job description that do not appear anywhere in your resume."
          emptyMessage="None. Your resume covers the key terms from this job description."
        />
      </div>
    </section>
  );
}
