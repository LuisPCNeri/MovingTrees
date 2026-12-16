# Team Policy for the Use of Artificial Intelligence

## Purpose

This policy describes how the MovingTrees team uses generative AI while
planning, implementing, testing, reviewing, and documenting the project. AI
tools can help the team work through ideas and repetitive tasks, but they do
not replace engineering judgment, peer review, or responsibility for the
submitted work.

## Global Declaration of AI Use

The MovingTrees team used **BigPickle, DeepSeek models, Claude models, and
Codex models**, according to the preference of each team member. These tools
were used as assistants during project work. The specific tool and model
depended on the team member and task.

This declaration names the tools used by the team as a whole; it does not mean
that every member used every tool or that any model produced a particular
feature independently. AI-assisted material must be reviewed by the
contributor before it is included in the repository, as described below.

## Acceptable uses

Team members may use AI tools to:

- brainstorm implementation options, user flows, and test cases;
- explain unfamiliar libraries, language features, errors, or build output;
- draft small code changes, tests, documentation, examples, and commit or PR
  text;
- review a diff for likely bugs, missing edge cases, security concerns, or
  readability issues;
- help interpret logs and suggest ways to reproduce a failure;
- translate or improve wording while preserving the team's intended meaning.

Use AI as a helper, not as the source of truth. Verify recommendations against
the current code, project requirements, official documentation, and test
results. Library APIs and security guidance can change, so check current
primary sources when correctness depends on current behavior.

## Human review and accountability

The contributor submitting a change remains responsible for it, including
AI-assisted changes. Before committing or opening a pull request, the
contributor should:

1. Read and understand the proposed changes well enough to explain them.
2. Check that the implementation fits the current architecture and does not
   introduce unrelated code.
3. Review security, privacy, correctness, licensing, and accessibility where
   relevant.
4. Run the tests and build checks appropriate to the change, and report any
   checks that could not be run.
5. Confirm that generated references, quotations, links, and claims are real
   and support what the document says.

AI output is not evidence that a feature works. Do not report tests as passing
unless they were actually run and passed.

## Privacy and project data

Do not submit secrets or sensitive information to an AI tool. This includes
credentials, access tokens, private keys, `.env` contents, personal data,
private customer or operational data, and non-public information that the team
is not authorized to share with that tool. Use synthetic examples or redact
identifiers when asking for help with logs or data.

Follow the terms and data-handling settings of the AI service being used. If a
task involves information whose sharing permissions are unclear, do not paste
it into an external AI service; ask the project owner or use an approved
environment.

## Code, licenses, and attribution

Do not ask an AI tool to reproduce a specific copyrighted implementation or
large passages from a source. Review generated code for copied material,
license obligations, insecure patterns, and invented APIs. When an AI response
relies on external technical claims, verify them and cite the original source
where citations are appropriate.

AI-assisted work does not remove existing attribution or license requirements.
Keep third-party code and assets under their applicable licenses and record
their source as required by the project.

## Policy maintenance

Review this policy when the team's tools or data-handling requirements change.
Updates should describe actual team practice and must not imply that AI output
was independently validated or authored by a human without review.
