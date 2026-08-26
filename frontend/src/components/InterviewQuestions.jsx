function QuestionGroup({ title, questions }) {
  if (!questions || questions.length === 0) {
    return null;
  }

  return (
    <div className="question-group">
      <h3>{title}</h3>
      <ol className="questions">
        {questions.map((item, index) => (
          <li key={`${title}-${index}`}>
            <span className={`difficulty ${item.difficulty.toLowerCase()}`}>{item.difficulty}</span>
            <span className="question-text">{item.question}</span>
          </li>
        ))}
      </ol>
    </div>
  );
}

export default function InterviewQuestions({ data }) {
  const total = data.technical.length + data.scenario.length + data.hr.length;

  return (
    <section className="card">
      <h2>Interview questions</h2>
      <p className="group-note">
        Generated from the technologies and responsibilities this job description actually names.
      </p>

      {total === 0 ? (
        <p className="empty">No questions were returned.</p>
      ) : (
        <>
          <QuestionGroup title="Technical" questions={data.technical} />
          <QuestionGroup title="Scenario" questions={data.scenario} />
          <QuestionGroup title="HR" questions={data.hr} />
        </>
      )}
    </section>
  );
}
