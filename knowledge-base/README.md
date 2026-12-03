# Knowledge base

Documents in this folder are loaded into the assistant's knowledge base **at application startup**.
The assistant uses them to answer domain questions and cites them as sources.

- **Supported formats**: `.pdf`, `.docx`, `.md`, `.markdown`, `.txt`
- **Max file size**: 20 MB (`rag.max-file-size`)
- **Subfolders** are scanned recursively. Citations show the path relative to this folder.
- **Changes need a restart.** Add, replace or remove files, then restart the app. There's no upload API.
- **Use another folder**: start the app with `--rag.documents-path=/path/to/docs`.
- Everything in this folder except this README and `samples/` is git-ignored.
- Documents are processed by **local** models only (Ollama). Their content never goes to an external AI provider.

## Startup summary

After startup the log lists every file:

```text
INFO  ai.rag : kb.ingest LOADED   policies/warranty.pdf passages=14
WARN  ai.rag : kb.ingest REJECTED scans/contract.pdf reason=NO_TEXT
INFO  ai.rag : kb.ready documentsLoaded=12 documentsRejected=1 passages=418 elapsedMs=18450
```

The same counts appear under `knowledgeBase` in `GET /api/health`.

| Reason | Meaning | Fix |
|---|---|---|
| `UNSUPPORTED_FORMAT` | The extension isn't one of the supported formats | Convert it to PDF, DOCX, Markdown or TXT |
| `TOO_LARGE` | The file is bigger than `rag.max-file-size` (20 MB) | Split the file, or raise the limit |
| `DUPLICATE` | Another file has byte-identical content; only the first one, in path order, is loaded | Remove the copy |
| `UNREADABLE` | The file is corrupt or couldn't be parsed | Re-export or re-save the file |
| `NO_TEXT` | No text could be extracted, e.g. a scanned PDF (there's no OCR) | Run OCR first, or provide a text version |
