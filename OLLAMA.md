# Ollama 

### Overviews :
The Ollama CLI provides a set of straightforward commands to download, run, and manage large language models locally
### Core Commands :
| Command | Description |
|---|---|
| `ollama serve` | Starts the background Ollama server (defaults to port `11434`). |
| `ollama run <model>` | Runs a model and opens an **interactive chat session**. |
| `ollama pull <model>` | Downloads a model from the registry without running it. |
| `ollama list` | Lists all downloaded models on your system (alias: `ollama ls`). |
| `ollama show <model>` | Displays architecture, parameters, and metadata for a model. |
| `ollama ps` | Shows which models are **currently loaded in memory (VRAM)**. |
| `ollama stop <model>` | Unloads a model from active memory. |
| `ollama rm <model>` | Deletes a downloaded model to free up space. |
| `ollama cp <src> <dest>` | Duplicates a model locally under a new name. |
| `ollama create <name> -f <file>` | Builds a custom model using a local `Modelfile`. |
| `ollama launch <tool>` | Configures and launches zero-config AI coding tools (e.g., `claude`, `opencode`). |

### In-Session Chat Commands :
| Command                         | What it does                                                                            |
| ------------------------------- | --------------------------------------------------------------------------------------- |
| `/set system <prompt>`          | Sets the **system prompt/instructions** that guide the model's behavior.                |
| `/set parameter <name> <value>` | Changes a model parameter for the current session, such as temperature or context size. |
| `/set verbose`                  | Enables more detailed information about the request/model execution.                    |
| `/set nothink`                  | Disables the model's thinking/reasoning mode, when supported by the model.              |
| `/set think`                    | Enables thinking/reasoning mode, when supported by the model.                           |
| `/set format json`              | Requests model output in JSON format.                                                   |
| `/set format <schema>`          | Specifies a JSON schema for structured output, when supported.                          |

### Command Line Tips

#### 1. /set system

This is probably the most useful option.

/set system "You are a Java and Spring Boot expert."

Everything you ask afterward is interpreted under that system instruction.

For example:

/set system "You are a Java and Spring Boot expert."

Explain dependency injection.

The model will answer with the behavior defined by the system prompt.

You can change it again:

/set system "You are a concise Java interview coach."
#### 2. /set parameter

You can change model parameters without restarting Ollama.

For example:

/set parameter temperature 0.2

Lower temperature generally makes responses more deterministic.

Another example:

/set parameter num_ctx 8192

This changes the context window size if the model/runtime supports that parameter.

You can inspect the available parameters with:

/show parameters
#### 3. /set think and /set nothink

For models that support thinking/reasoning:

/set think

enables thinking, while:

/set nothink

disables it.

The exact behavior depends on the model you're running.

#### 4. /set format

For structured output, you can request JSON:

/set format json

Then ask something like:

Extract the person's name and age.

The model will attempt to return JSON rather than ordinary prose.

For more control, you can provide a JSON schema.

Important distinction

/set changes the current interactive session. It doesn't modify the underlying model itself.

For example:

ollama run qwen3.5
/set system "You are a Java expert."

does not permanently change qwen3.5.

If you want a reusable customized model with permanent instructions/parameters, that's where an Ollama Modelfile and:

ollama create my-java-expert -f Modelfile

become useful.
### Embedding model (knowledge base)

The knowledge base (RAG) embeds documents with a separate Ollama embedding model:

```bash
ollama pull nomic-embed-text
```

To use a different model, set `ai.ollama.embedding-model` (for example `mxbai-embed-large`) and restart.
The `search_document:` / `search_query:` prefixes are added only for `nomic` models.
Changing the embedding model rebuilds the in-memory index at startup, so nothing else needs migrating.
After changing models, re-run the evaluation suite and adjust `rag.min-score` if hit rates drop.
