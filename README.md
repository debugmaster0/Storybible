# Story Bible

Give it a manuscript and it makes reference documents for the writer. The AI runs on your own
computer through [Ollama](https://ollama.com), so your story is not sent anywhere.

## Run it

```bash
./storybible
```

Pick a story (it lists those in this folder and the one above, or drag a file in), then pick:

| Choice | What you get | File, next to your story |
|---|---|---|
| All | The four below except the screenplay | |
| Story bible | Synopsis, continuity check, characters, locations, technology, chapter details | `-story-bible.md` |
| Timeline | Day, time, place and who is there, chapter by chapter | `-timeline.md` |
| Prose report | Overused words, filter words, long sentences, repeated openings (no AI, seconds) | `-prose.md` |
| Corrections | Edit your fixes and remake reports with them | `-corrections.txt` |
| Screenplay | Draft script of the whole story or one chapter, in [Fountain](https://fountain.io) | `-screenplay.fountain` |

A report is never silently lost: if a new one differs, the old one moves to a `previous/` folder.

## Setup (once)

```bash
brew install openjdk maven ollama
```

Keep this running in its own terminal tab while you use the tool:

```bash
ollama serve
```

Download the model (about 8 GB):

```bash
ollama pull gemma4:12b
```

## Corrections

```
# The same person or thing everywhere
Warrior = William Berneth
# Only in one chapter (also separates two people who share a name)
Chapter 9: The old man = One-eyed man
# Something the AI should know
note: In chapter 2, the sister on the beach is a dream.
```

Write the left side as it appears in the report or script. Renames are applied by code. Notes are
only passed to the AI, which may not follow them, and adding one makes the screenplay and timeline
start over.

## Without the menu

```bash
./storybible ~/Documents/mystory.docx              # story bible
./storybible ~/Documents/mystory.docx --timeline
./storybible ~/Documents/mystory.docx --prose
./storybible ~/Documents/mystory.docx -sp --chapter 4
./storybible ~/Documents/mystory.docx --dry-run    # check the chapters found
```

Also: `--out <file>`, `--corrections <file>`, `--model <ollama model name>`.

## Good to know

- **Formats:** .txt, .md, .docx, .pdf (with a text layer, not scans), .pages (Mac with Pages; the
  first run asks permission to control Pages). Save old .doc files as .docx.
- **Chapters** come from titles like "Chapter 3" or "Prologue", failing that from heading styles,
  failing that the text is cut into sections. Page numbers appear only for .pdf and .pages.
- **Speed:** AI reports on a full manuscript take a while. Finished pieces are saved in
  `.storybible-cache/` next to the story, so a repeat run only redoes what changed. That folder
  holds story details and can be deleted at any time.
- **Accuracy:** a local model misses things. Read the reports against your draft. Timeline days are
  estimates that ignore totals such as "two months". The screenplay check only confirms quoted lines
  are present, not who says them.

## Code

Under `src/main/java/storybible`:

| Path | Purpose |
|---|---|
| `Main`, `Menu`, `Jobs` | Command line, menu, and the work both of them start |
| `reader/`, `ChapterSplitter`, `Chapter` | File formats to chapters |
| `ai/` | Ollama calls and the saved answers |
| `story/`, `timeline/`, `screenplay/`, `prose/` | One folder per report |
| `Corrections` | The corrections file |

After changing code, `mvn package` builds and runs the tests.

## License

[MIT](LICENSE)
