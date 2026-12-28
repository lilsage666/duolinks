# Local-only CPU recognition. No network requests, no permanent recording copy.
import sys
sys.path = [entry for entry in sys.path if entry]
import os, json
os.environ["HF_HUB_OFFLINE"]="1"
os.environ["TRANSFORMERS_OFFLINE"]="1"
try:
    from faster_whisper import WhisperModel
except (ImportError, OSError):
    sys.exit(41)
try:
    model=WhisperModel(sys.argv[1], device="cpu",compute_type="int8",local_files_only=True,cpu_threads=4)
except Exception:
    sys.exit(42)
if sys.argv[2] == '--probe':
    sys.stdout.buffer.write(b'ready')
    sys.exit(0)
segments,_=model.transcribe(sys.argv[2],beam_size=3,task="transcribe",vad_filter=True,condition_on_previous_text=False,initial_prompt="使用简体中文转写中文语音，英文和代码保留原语言、标点及专业术语。")
text="".join(s.text for s in segments).strip()
sys.stdout.buffer.write(json.dumps({"text":text},ensure_ascii=False).encode("utf-8"))
