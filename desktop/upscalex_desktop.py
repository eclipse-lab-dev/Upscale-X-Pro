#!/usr/bin/env python3
"""
UpscaleX Pro — Windows Desktop Companion App (PySide6)
Developer: Rahul Debnath • @eclipse-lab-dev
Repository: eclipse-lab-dev/Upscale-X-Pro
Eclipse Core ID: upscalexpro

Features:
- 2 Dark Themes ONLY (no Crimson/Red): Aurora Glass (Default) & AMOLED Ghost
- Live Video Ambient Color extracted from selected/active video frame (FFmpeg + Pillow)
- Engine 1: Real-ESRGAN NCNN Vulkan (AMD / NVIDIA / Intel GPU, auto-downloaded on first use)
- Engine 2: FFmpeg Fast-AI (instant offline Lanczos + CAS / unsharp + hqdn3d)
- True 2x & 4x output resolution (no artificial 1080p caps), BT.709 color tags, verbatim audio copy
- QThread background pipeline with live frame counter, %, FPS, ETA, and immediate Cancel
- System Tray background execution & Windows toast notifications with Open Output Folder action
- Eclipse Core remote control sync & GitHub Releases Windows .exe updater
"""

from __future__ import annotations

import base64
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import urllib.parse
import uuid
import webbrowser
import zipfile
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Dict, List, Optional, Tuple

import requests
from PIL import Image
from PySide6.QtCore import (
    QByteArray,
    QPoint,
    QRect,
    QRectF,
    QSize,
    Qt,
    QThread,
    QTimer,
    QUrl,
    Signal,
)
from PySide6.QtGui import (
    QColor,
    QDesktopServices,
    QDragEnterEvent,
    QDropEvent,
    QFont,
    QIcon,
    QLinearGradient,
    QPainter,
    QPainterPath,
    QPen,
    QPixmap,
    QRadialGradient,
)
from PySide6.QtWidgets import (
    QApplication,
    QCheckBox,
    QComboBox,
    QDialog,
    QFileDialog,
    QFrame,
    QGridLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QMainWindow,
    QMenu,
    QMessageBox,
    QProgressBar,
    QPushButton,
    QScrollArea,
    QSizePolicy,
    QStackedWidget,
    QSystemTrayIcon,
    QVBoxLayout,
    QWidget,
)

# ---------------------------------------------------------------------------
# Constants & Identity
# ---------------------------------------------------------------------------

APP_NAME = "UpscaleX Pro"
APP_VERSION = "1.0.6"
APP_BUILD = 7
DEVELOPER_CREDIT = "Built by Rahul Debnath • @eclipse-lab-dev"
REPO_SLUG = "eclipse-lab-dev/Upscale-X-Pro"
ECLIPSE_APP_ID = "upscalexpro"

ECLIPSE_API_URL = (
    "https://api.github.com/repos/eclipse-lab-dev/Hikari-Deck/"
    "contents/remote-control/apps-config.json"
)
ECLIPSE_RAW_URL = (
    "https://raw.githubusercontent.com/eclipse-lab-dev/Hikari-Deck/"
    "main/remote-control/apps-config.json"
)
RELEASES_LATEST_API_URL = (
    f"https://api.github.com/repos/{REPO_SLUG}/releases/latest"
)
RELEASES_PAGE_URL = f"https://github.com/{REPO_SLUG}/releases"

REAL_ESRGAN_ZIP_URL = (
    "https://github.com/xinntao/Real-ESRGAN/releases/download/"
    "v0.2.5.0/realesrgan-ncnn-vulkan-20220424-windows.zip"
)

SUPPORTED_VIDEO_EXTS = {".mp4", ".mkv", ".mov", ".webm"}
CREATE_NO_WINDOW = 0x08000000 if os.name == "nt" else 0

ENGINE_ESRGAN = "realesrgan_vulkan"
ENGINE_FFMPEG = "ffmpeg_fast_ai"

MODELS = [
    ("realesr-animevideov3", "realesr-animevideov3 (Fast Video AI)", True),
    ("realesrgan-x4plus", "realesrgan-x4plus (General Detail)", False),
    ("realesrgan-x4plus-anime", "realesrgan-x4plus-anime (Anime 4x)", False),
]

PROFILES = [
    ("live_action", "Live Action"),
    ("anime", "Anime"),
    ("low_light", "Low-Light"),
]

CODECS = [
    ("h265", "H.265 HEVC"),
    ("h264", "H.264 AVC"),
]

QUALITIES = [
    ("high", "High"),
    ("ultra", "Ultra"),
]

THEME_AURORA = "aurora_glass"
THEME_AMOLED = "amoled_ghost"


# ---------------------------------------------------------------------------
# Paths & Resource Helpers
# ---------------------------------------------------------------------------

def get_app_data_dir() -> Path:
    if os.name == "nt":
        base = Path(os.environ.get("LOCALAPPDATA") or (Path.home() / "AppData" / "Local"))
    else:
        base = Path(os.environ.get("XDG_DATA_HOME") or (Path.home() / ".local" / "share"))
    target = base / "UpscaleXPro"
    target.mkdir(parents=True, exist_ok=True)
    return target


def get_default_output_dir() -> Path:
    target = Path.home() / "Videos" / "UpscaleXPro"
    target.mkdir(parents=True, exist_ok=True)
    return target


APP_DATA_DIR = get_app_data_dir()
ESRGAN_DIR = APP_DATA_DIR / "realesrgan"
TEMP_ROOT_DIR = APP_DATA_DIR / "temp"
ECLIPSE_CACHE_FILE = APP_DATA_DIR / "eclipse_cache.json"
HISTORY_FILE = APP_DATA_DIR / "history.json"
SETTINGS_FILE = APP_DATA_DIR / "settings.json"


def resource_path(rel_path: str) -> Path:
    """Resolve bundled resources for both PyInstaller onefile and source runs."""
    meipass = getattr(sys, "_MEIPASS", None)
    if meipass:
        candidate = Path(meipass) / rel_path
        if candidate.exists():
            return candidate
    local = Path(__file__).resolve().parent / rel_path
    if local.exists():
        return local
    return Path(__file__).resolve().parent.parent / rel_path


def find_ffmpeg_exe() -> Optional[str]:
    """Locate bundled imageio-ffmpeg executable first, then system PATH."""
    try:
        import imageio_ffmpeg  # type: ignore

        exe = imageio_ffmpeg.get_ffmpeg_exe()
        if exe and Path(exe).exists():
            return exe
    except Exception:
        pass
    return shutil.which("ffmpeg")


def find_esrgan_exe() -> Optional[Path]:
    if not ESRGAN_DIR.exists():
        return None
    direct = ESRGAN_DIR / "realesrgan-ncnn-vulkan.exe"
    if direct.exists():
        return direct
    for p in ESRGAN_DIR.rglob("realesrgan-ncnn-vulkan.exe"):
        return p
    return None


def is_esrgan_cached() -> bool:
    exe = find_esrgan_exe()
    if not exe:
        return False
    models_dir = exe.parent / "models"
    return models_dir.is_dir() and any(models_dir.glob("*.bin"))


def subprocess_kwargs() -> Dict[str, object]:
    kw: Dict[str, object] = {}
    if os.name == "nt":
        si = subprocess.STARTUPINFO()
        si.dwFlags |= subprocess.STARTF_USESHOWWINDOW
        kw["creationflags"] = CREATE_NO_WINDOW
        kw["startupinfo"] = si
    return kw


def open_path_in_os(target: Path) -> None:
    try:
        if os.name == "nt":
            os.startfile(str(target))  # type: ignore[attr-defined]
        else:
            QDesktopServices.openUrl(QUrl.fromLocalFile(str(target)))
    except Exception:
        QDesktopServices.openUrl(QUrl.fromLocalFile(str(target)))


def format_size(size_bytes: int) -> str:
    if size_bytes <= 0:
        return "0 B"
    val = float(size_bytes)
    for unit in ("B", "KB", "MB", "GB", "TB"):
        if val < 1024.0 or unit == "TB":
            return f"{val:.1f} {unit}" if unit != "B" else f"{int(val)} B"
        val /= 1024.0
    return f"{val:.1f} TB"


def format_duration(seconds: float) -> str:
    total = max(0, int(round(seconds)))
    hrs, rem = divmod(total, 3600)
    mins, secs = divmod(rem, 60)
    if hrs > 0:
        return f"{hrs}:{mins:02d}:{secs:02d}"
    return f"{mins}:{secs:02d}"


def even_int(value: int) -> int:
    return max(2, (int(value) // 2) * 2)


def resolution_tier(width: int, height: int) -> str:
    short = min(width, height)
    if short >= 4320:
        return "8K"
    if short >= 2160:
        return "4K"
    if short >= 1440:
        return "1440p"
    if short >= 1080:
        return "1080p"
    if short >= 720:
        return "720p"
    if short >= 480:
        return "480p"
    return f"{short}p" if short > 0 else "HD"


def unique_output_path(output_dir: Path, stem: str, scale: int, tag: str) -> Path:
    output_dir.mkdir(parents=True, exist_ok=True)
    safe_stem = re.sub(r'[<>:"/\\|?*]+', "_", stem).strip(" .") or "upscaled_video"
    base = f"{safe_stem}_{scale}x_{tag}"
    candidate = output_dir / f"{base}.mp4"
    idx = 1
    while candidate.exists():
        candidate = output_dir / f"{base}_{idx}.mp4"
        idx += 1
    return candidate


def parse_version_tuple(raw: str) -> Tuple[int, ...]:
    nums = [int(x) for x in re.findall(r"\d+", raw or "")]
    return tuple(nums) if nums else (0,)


def load_app_icon() -> QIcon:
    for rel in (
        "assets/app_icon.ico",
        "assets/app_icon.png",
        "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
    ):
        p = resource_path(rel)
        if p.exists():
            icon = QIcon(str(p))
            if not icon.isNull():
                return icon
    # Clean programmatic fallback icon (Aurora violet rounded square with sparkle)
    pm = QPixmap(128, 128)
    pm.fill(Qt.GlobalColor.transparent)
    painter = QPainter(pm)
    painter.setRenderHint(QPainter.RenderHint.Antialiasing)
    grad = QLinearGradient(0, 0, 128, 128)
    grad.setColorAt(0.0, QColor("#3E286B"))
    grad.setColorAt(1.0, QColor("#140D28"))
    painter.setBrush(grad)
    painter.setPen(QPen(QColor(255, 255, 255, 80), 3))
    painter.drawRoundedRect(6, 6, 116, 116, 28, 28)
    painter.setPen(QColor("#FFFFFF"))
    font = QFont("Segoe UI", 42, QFont.Weight.Bold)
    painter.setFont(font)
    painter.drawText(pm.rect(), Qt.AlignmentFlag.AlignCenter, "UX")
    painter.end()
    return QIcon(pm)


# ---------------------------------------------------------------------------
# Data Models
# ---------------------------------------------------------------------------

@dataclass
class VideoInfo:
    path: str
    file_name: str
    width: int
    height: int
    fps: float
    duration_s: float
    file_size: int
    has_audio: bool = False
    audio_codec: str = ""
    video_codec: str = ""
    rotation: int = 0
    ambient_primary: str = "#5A3FA3"
    ambient_secondary: str = "#C98CA7"
    thumb_png: bytes = b""

    @property
    def eff_width(self) -> int:
        return self.height if abs(self.rotation) in (90, 270) else self.width

    @property
    def eff_height(self) -> int:
        return self.width if abs(self.rotation) in (90, 270) else self.height

    def target_resolution(self, scale: int) -> Tuple[int, int]:
        return even_int(self.eff_width * scale), even_int(self.eff_height * scale)


@dataclass
class UpscaleJob:
    job_id: str
    source_path: str
    file_name: str
    source_w: int
    source_h: int
    target_w: int
    target_h: int
    fps: float
    duration_s: float
    has_audio: bool
    audio_codec: str
    engine: str
    model: str
    scale: int
    codec: str
    quality: str
    profile: str
    output_dir: str
    ambient_primary: str = "#5A3FA3"
    ambient_secondary: str = "#C98CA7"
    status: str = "Queued"
    progress: float = 0.0
    stage: str = "Waiting to start"
    processed_frames: int = 0
    total_frames: int = 0
    current_fps: float = 0.0
    eta_s: float = 0.0
    output_path: str = ""
    error_message: str = ""
    created_at: float = field(default_factory=time.time)


@dataclass
class HistoryEntry:
    entry_id: str
    file_name: str
    output_path: str
    input_res: str
    output_res: str
    scale: int
    engine_label: str
    codec_label: str
    file_size: int
    completed_at: float

    @classmethod
    def from_dict(cls, data: dict) -> "HistoryEntry":
        return cls(
            entry_id=str(data.get("entry_id", uuid.uuid4().hex)),
            file_name=str(data.get("file_name", "video.mp4")),
            output_path=str(data.get("output_path", "")),
            input_res=str(data.get("input_res", "")),
            output_res=str(data.get("output_res", "")),
            scale=int(data.get("scale", 2)),
            engine_label=str(data.get("engine_label", "AI")),
            codec_label=str(data.get("codec_label", "H.265")),
            file_size=int(data.get("file_size", 0)),
            completed_at=float(data.get("completed_at", time.time())),
        )


@dataclass
class EclipseConfig:
    app_id: str = ECLIPSE_APP_ID
    maintenance_mode: bool = False
    maintenance_message: str = ""
    banner_enabled: bool = False
    banner_title: str = ""
    banner_message: str = ""
    banner_url: str = ""
    feature_flags: Dict[str, bool] = field(default_factory=dict)
    remote_vars: Dict[str, str] = field(default_factory=dict)
    source: str = "default"
    synced_at: float = 0.0

    @classmethod
    def parse_raw(cls, payload: dict, source: str = "remote") -> "EclipseConfig":
        node: Optional[dict] = None
        apps = payload.get("apps")
        if isinstance(apps, dict) and isinstance(apps.get(ECLIPSE_APP_ID), dict):
            node = apps[ECLIPSE_APP_ID]
        elif isinstance(apps, list):
            for item in apps:
                if isinstance(item, dict) and item.get("appId") == ECLIPSE_APP_ID:
                    node = item
                    break
        elif isinstance(payload.get(ECLIPSE_APP_ID), dict):
            node = payload[ECLIPSE_APP_ID]
        else:
            node = payload

        if not isinstance(node, dict):
            return cls(source=source, synced_at=time.time())

        maint_raw = node.get("maintenanceMode", node.get("maintenance", False))
        maint_mode = bool(maint_raw.get("enabled", False)) if isinstance(maint_raw, dict) else bool(maint_raw)
        maint_msg = (
            str(maint_raw.get("message", ""))
            if isinstance(maint_raw, dict)
            else str(node.get("maintenanceMessage", ""))
        )

        banner = node.get("banner") if isinstance(node.get("banner"), dict) else {}
        flags_raw = node.get("featureFlags") if isinstance(node.get("featureFlags"), dict) else {}
        vars_raw = node.get("remoteVars") if isinstance(node.get("remoteVars"), dict) else {}

        return cls(
            app_id=str(node.get("appId", ECLIPSE_APP_ID)),
            maintenance_mode=maint_mode,
            maintenance_message=maint_msg,
            banner_enabled=bool(banner.get("enabled", False)),
            banner_title=str(banner.get("title", "")),
            banner_message=str(banner.get("message", "")),
            banner_url=str(banner.get("url", "")),
            feature_flags={str(k): bool(v) for k, v in flags_raw.items()},
            remote_vars={str(k): str(v) for k, v in vars_raw.items()},
            source=source,
            synced_at=time.time(),
        )


# ---------------------------------------------------------------------------
# Video Probe & Live Ambient Color Extraction
# ---------------------------------------------------------------------------

def probe_video(path: str) -> VideoInfo:
    file_path = Path(path)
    if not file_path.exists():
        raise FileNotFoundError(f"Video file not found: {path}")
    ffmpeg_exe = find_ffmpeg_exe()
    if not ffmpeg_exe:
        raise RuntimeError("FFmpeg binary not found. Please ensure imageio-ffmpeg is installed.")

    cmd = [ffmpeg_exe, "-hide_banner", "-i", str(file_path)]
    proc = subprocess.run(
        cmd,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=25,
        **subprocess_kwargs(),
    )
    info = proc.stderr or ""

    duration_s = 0.0
    m_dur = re.search(r"Duration:\s*(\d+):(\d+):(\d+(?:\.\d+)?)", info)
    if m_dur:
        duration_s = int(m_dur.group(1)) * 3600 + int(m_dur.group(2)) * 60 + float(m_dur.group(3))

    width = 0
    height = 0
    fps = 30.0
    video_codec = ""
    has_audio = False
    audio_codec = ""
    rotation = 0

    for line in info.splitlines():
        if "Video:" in line and width == 0:
            m_vc = re.search(r"Video:\s*([a-zA-Z0-9_]+)", line)
            if m_vc:
                video_codec = m_vc.group(1)
            m_res = re.search(r"(?<![a-zA-Z0-9])(\d{2,5})x(\d{2,5})(?![a-zA-Z0-9])", line)
            if m_res:
                width = int(m_res.group(1))
                height = int(m_res.group(2))
            m_fps = re.search(r"(\d+(?:\.\d+)?)\s*fps", line)
            if m_fps:
                fps = float(m_fps.group(1))
            else:
                m_tbr = re.search(r"(\d+(?:\.\d+)?)\s*tbr", line)
                if m_tbr:
                    fps = float(m_tbr.group(1))
        elif "Audio:" in line and not has_audio:
            has_audio = True
            m_ac = re.search(r"Audio:\s*([a-zA-Z0-9_]+)", line)
            if m_ac:
                audio_codec = m_ac.group(1)
        elif "rotation of" in line:
            m_rot = re.search(r"rotation of\s*(-?\d+)", line)
            if m_rot:
                rotation = int(m_rot.group(1)) % 360
        elif "rotate" in line and ":" in line:
            m_rot = re.search(r"rotate\s*:\s*(-?\d+)", line)
            if m_rot:
                rotation = int(m_rot.group(1)) % 360

    if width <= 0 or height <= 0:
        raise ValueError("Could not read video dimensions. Ensure the file is a valid video.")
    fps = max(1.0, min(240.0, fps))

    thumb_bytes, amb_p, amb_s = extract_thumbnail_and_ambient(ffmpeg_exe, file_path, duration_s)

    return VideoInfo(
        path=str(file_path),
        file_name=file_path.name,
        width=width,
        height=height,
        fps=fps,
        duration_s=duration_s,
        file_size=file_path.stat().st_size,
        has_audio=has_audio,
        audio_codec=audio_codec,
        video_codec=video_codec,
        rotation=rotation,
        ambient_primary=amb_p,
        ambient_secondary=amb_s,
        thumb_png=thumb_bytes,
    )


def extract_thumbnail_and_ambient(
    ffmpeg_exe: str, video_path: Path, duration_s: float
) -> Tuple[bytes, str, str]:
    seek_s = min(max(0.5, duration_s * 0.15), 5.0) if duration_s > 1.0 else 0.0
    cmd = [
        ffmpeg_exe,
        "-hide_banner",
        "-loglevel",
        "error",
        "-ss",
        f"{seek_s:.2f}",
        "-i",
        str(video_path),
        "-frames:v",
        "1",
        "-vf",
        "scale=320:-2",
        "-f",
        "image2pipe",
        "-vcodec",
        "png",
        "-",
    ]
    try:
        proc = subprocess.run(
            cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            timeout=15,
            **subprocess_kwargs(),
        )
        raw = proc.stdout or b""
        if not raw:
            return b"", "#5A3FA3", "#C98CA7"
        from io import BytesIO

        img = Image.open(BytesIO(raw)).convert("RGB")
        small = img.resize((48, 48), Image.Resampling.BILINEAR)
        quant = small.quantize(colors=6, method=Image.Quantize.MEDIANCUT).convert("RGB")
        palette_counts = sorted(quant.getcolors(maxcolors=256) or [], key=lambda x: x[0], reverse=True)

        picked: List[Tuple[int, int, int]] = []
        for _, rgb in palette_counts:
            r, g, b = rgb
            # Skip near-pure black or flat grey-white so ambient glow stays rich and silky
            lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
            sat = max(r, g, b) - min(r, g, b)
            if 28 < lum < 225 and sat > 18:
                picked.append((r, g, b))
        if not picked and palette_counts:
            picked = [c[1] for c in palette_counts[:2]]

        def soft_hex(rgb: Tuple[int, int, int], default: str) -> str:
            if not rgb:
                return default
            r, g, b = rgb
            return f"#{max(0, min(255, r)):02X}{max(0, min(255, g)):02X}{max(0, min(255, b)):02X}"

        primary = soft_hex(picked[0], "#5A3FA3") if picked else "#5A3FA3"
        secondary = (
            soft_hex(picked[1], "#C98CA7")
            if len(picked) > 1
            else soft_hex(
                (min(255, picked[0][0] + 45), min(255, picked[0][1] + 25), min(255, picked[0][2] + 55)),
                "#C98CA7",
            )
            if picked
            else "#C98CA7"
        )
        return raw, primary, secondary
    except Exception:
        return b"", "#5A3FA3", "#C98CA7"


def ffmpeg_supports_filter(ffmpeg_exe: str, filter_name: str) -> bool:
    try:
        proc = subprocess.run(
            [ffmpeg_exe, "-hide_banner", "-filters"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=10,
            **subprocess_kwargs(),
        )
        pattern = rf"\b{re.escape(filter_name)}\b"
        return bool(re.search(pattern, proc.stdout or ""))
    except Exception:
        return False


def safe_extract_zip(zip_path: Path, dest_dir: Path) -> None:
    dest_resolved = dest_dir.resolve()
    with zipfile.ZipFile(zip_path, "r") as zf:
        for member in zf.infolist():
            member_path = (dest_resolved / member.filename).resolve()
            if not str(member_path).startswith(str(dest_resolved) + os.sep) and member_path != dest_resolved:
                raise RuntimeError("Blocked unsafe zip entry path.")
            zf.extract(member, dest_resolved)


# ---------------------------------------------------------------------------
# Background Workers (QThread)
# ---------------------------------------------------------------------------

class ProbeWorker(QThread):
    finished_probe = Signal(object)
    failed_probe = Signal(str)

    def __init__(self, path: str, parent=None) -> None:
        super().__init__(parent)
        self.path = path

    def run(self) -> None:
        try:
            info = probe_video(self.path)
            self.finished_probe.emit(info)
        except Exception as exc:
            self.failed_probe.emit(str(exc))


class EsrganDownloadWorker(QThread):
    progress = Signal(int, str)
    completed = Signal(str)
    failed = Signal(str)

    def __init__(self, parent=None) -> None:
        super().__init__(parent)
        self._cancelled = False

    def cancel(self) -> None:
        self._cancelled = True

    def run(self) -> None:
        try:
            download_esrgan_bundle(
                cancel_check=lambda: self._cancelled,
                on_progress=lambda pct, msg: self.progress.emit(pct, msg),
            )
            exe = find_esrgan_exe()
            self.completed.emit(str(exe or ESRGAN_DIR))
        except InterruptedError:
            self.failed.emit("Download cancelled.")
        except Exception as exc:
            self.failed.emit(str(exc))


def download_esrgan_bundle(cancel_check, on_progress) -> Path:
    if is_esrgan_cached():
        exe = find_esrgan_exe()
        if exe:
            return exe

    ESRGAN_DIR.mkdir(parents=True, exist_ok=True)
    zip_part = ESRGAN_DIR / "realesrgan-windows.zip.part"
    zip_final = ESRGAN_DIR / "realesrgan-windows.zip"

    on_progress(1, "Connecting to Real-ESRGAN release...")
    try:
        with requests.get(
            REAL_ESRGAN_ZIP_URL,
            stream=True,
            timeout=(15, 60),
            headers={"User-Agent": f"UpscaleXPro-Desktop/{APP_VERSION}"},
        ) as resp:
            resp.raise_for_status()
            total = int(resp.headers.get("Content-Length") or 0)
            downloaded = 0
            with open(zip_part, "wb") as fh:
                for chunk in resp.iter_content(chunk_size=1024 * 256):
                    if cancel_check():
                        raise InterruptedError("Download cancelled")
                    if not chunk:
                        continue
                    fh.write(chunk)
                    downloaded += len(chunk)
                    if total > 0:
                        pct = int(min(88, (downloaded / total) * 88))
                        on_progress(
                            pct,
                            f"Downloading Real-ESRGAN Vulkan ({format_size(downloaded)} / {format_size(total)})",
                        )
                    else:
                        on_progress(40, f"Downloading Real-ESRGAN Vulkan ({format_size(downloaded)})")

        if cancel_check():
            raise InterruptedError("Download cancelled")

        zip_part.replace(zip_final)
        on_progress(90, "Extracting Real-ESRGAN Vulkan GPU binaries & models...")
        safe_extract_zip(zip_final, ESRGAN_DIR)
        zip_final.unlink(missing_ok=True)

        exe = find_esrgan_exe()
        if not exe:
            raise RuntimeError("Archive extracted, but realesrgan-ncnn-vulkan.exe was not found.")
        on_progress(100, "Real-ESRGAN Vulkan ready.")
        return exe
    finally:
        if zip_part.exists():
            zip_part.unlink(missing_ok=True)
        if zip_final.exists():
            zip_final.unlink(missing_ok=True)


class EclipseSyncWorker(QThread):
    synced = Signal(object)

    def run(self) -> None:
        headers = {"User-Agent": f"UpscaleXPro-Desktop/{APP_VERSION}"}
        # 1) GitHub Contents API
        try:
            r = requests.get(ECLIPSE_API_URL, headers=headers, timeout=10)
            if r.ok:
                meta = r.json()
                content_b64 = meta.get("content", "")
                if content_b64:
                    decoded = base64.b64decode(content_b64).decode("utf-8")
                    payload = json.loads(decoded)
                    ECLIPSE_CACHE_FILE.write_text(json.dumps(payload, indent=2), encoding="utf-8")
                    self.synced.emit(EclipseConfig.parse_raw(payload, source="github-api"))
                    return
        except Exception:
            pass

        # 2) Raw GitHub fallback
        try:
            r = requests.get(ECLIPSE_RAW_URL, headers=headers, timeout=10)
            if r.ok:
                payload = r.json()
                ECLIPSE_CACHE_FILE.write_text(json.dumps(payload, indent=2), encoding="utf-8")
                self.synced.emit(EclipseConfig.parse_raw(payload, source="github-raw"))
                return
        except Exception:
            pass

        # 3) Local JSON cache fallback
        try:
            if ECLIPSE_CACHE_FILE.exists():
                payload = json.loads(ECLIPSE_CACHE_FILE.read_text(encoding="utf-8"))
                self.synced.emit(EclipseConfig.parse_raw(payload, source="cache"))
                return
        except Exception:
            pass

        self.synced.emit(EclipseConfig(source="offline", synced_at=time.time()))


class UpdateCheckWorker(QThread):
    result = Signal(dict)

    def run(self) -> None:
        try:
            r = requests.get(
                RELEASES_LATEST_API_URL,
                headers={"User-Agent": f"UpscaleXPro-Desktop/{APP_VERSION}"},
                timeout=12,
            )
            r.raise_for_status()
            data = r.json()
            tag = str(data.get("tag_name") or "").lstrip("vV")
            html_url = str(data.get("html_url") or RELEASES_PAGE_URL)
            exe_url = ""
            for asset in data.get("assets") or []:
                name = str(asset.get("name") or "")
                if name.lower().endswith(".exe"):
                    exe_url = str(asset.get("browser_download_url") or "")
                    break
            has_update = bool(tag) and parse_version_tuple(tag) > parse_version_tuple(APP_VERSION)
            self.result.emit(
                {
                    "ok": True,
                    "has_update": has_update,
                    "latest_version": tag or APP_VERSION,
                    "release_url": html_url,
                    "exe_url": exe_url or html_url,
                    "notes": str(data.get("body") or "")[:500],
                }
            )
        except Exception as exc:
            self.result.emit({"ok": False, "error": str(exc)})


class UpscaleWorker(QThread):
    progress = Signal(str, float, str, int, int, float, float)  # id, frac, stage, done, total, fps, eta
    completed = Signal(str, str, int)  # job_id, output_path, size_bytes
    failed = Signal(str, str, bool)  # job_id, message, was_cancelled

    def __init__(self, job: UpscaleJob, parent=None) -> None:
        super().__init__(parent)
        self.job = job
        self._cancel_event = threading.Event()
        self._proc_lock = threading.Lock()
        self._active_proc: Optional[subprocess.Popen] = None

    def cancel(self) -> None:
        self._cancel_event.set()
        with self._proc_lock:
            proc = self._active_proc
        if proc is not None and proc.poll() is None:
            try:
                proc.terminate()
                proc.wait(timeout=1.5)
            except Exception:
                try:
                    proc.kill()
                except Exception:
                    pass

    def _is_cancelled(self) -> bool:
        return self._cancel_event.is_set()

    def _set_proc(self, proc: Optional[subprocess.Popen]) -> None:
        with self._proc_lock:
            self._active_proc = proc

    def _emit(
        self,
        frac: float,
        stage: str,
        done: int = 0,
        total: int = 0,
        fps: float = 0.0,
        eta: float = 0.0,
    ) -> None:
        self.progress.emit(
            self.job.job_id,
            max(0.0, min(1.0, frac)),
            stage,
            done,
            total,
            max(0.0, fps),
            max(0.0, eta),
        )

    def _run_process_check(self, cmd: List[str], label: str) -> None:
        if self._is_cancelled():
            raise InterruptedError("Cancelled by user")
        proc = subprocess.Popen(
            cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            encoding="utf-8",
            errors="replace",
            **subprocess_kwargs(),
        )
        self._set_proc(proc)
        try:
            _, stderr = proc.communicate()
        finally:
            self._set_proc(None)
        if self._is_cancelled():
            raise InterruptedError("Cancelled by user")
        if proc.returncode != 0:
            tail = (stderr or "").strip().splitlines()[-4:]
            raise RuntimeError(f"{label} failed: {' | '.join(tail) or f'exit {proc.returncode}'}")

    def _build_encode_args(self) -> List[str]:
        if self.job.codec == "h265":
            crf = "16" if self.job.quality == "ultra" else "20"
            return [
                "-c:v", "libx265",
                "-preset", "medium",
                "-crf", crf,
                "-tag:v", "hvc1",
            ]
        crf = "15" if self.job.quality == "ultra" else "19"
        return [
            "-c:v", "libx264",
            "-preset", "medium",
            "-crf", crf,
            "-profile:v", "high",
        ]

    @staticmethod
    def _bt709_args() -> List[str]:
        return [
            "-pix_fmt", "yuv420p",
            "-colorspace", "bt709",
            "-color_primaries", "bt709",
            "-color_trc", "bt709",
            "-color_range", "tv",
        ]

    def _audio_args_copy(self) -> List[str]:
        return ["-c:a", "copy"] if self.job.has_audio else ["-an"]

    def _audio_args_aac(self) -> List[str]:
        return ["-c:a", "aac", "-b:a", "192k"] if self.job.has_audio else ["-an"]

    def _profile_filter_chain(self, ffmpeg_exe: str, include_scale: bool) -> str:
        filters: List[str] = []
        if include_scale:
            filters.append(
                f"scale={self.job.target_w}:{self.job.target_h}:flags=lanczos+accurate_rnd+full_chroma_int"
            )
        has_cas = ffmpeg_supports_filter(ffmpeg_exe, "cas")
        if self.job.profile == "low_light":
            filters.append("hqdn3d=2.2:1.6:3.0:2.2")
            if has_cas:
                filters.append("cas=strength=0.30")
            else:
                filters.append("unsharp=3:3:0.45:3:3:0.0")
        elif self.job.profile == "anime":
            if has_cas:
                filters.append("cas=strength=0.40")
            filters.append("unsharp=3:3:0.60:3:3:0.0")
        else:  # live_action
            if has_cas:
                filters.append("cas=strength=0.45")
            else:
                filters.append("unsharp=5:5:0.75:3:3:0.0")
        return ",".join(filters)

    def _run_ffmpeg_with_progress(
        self,
        cmd: List[str],
        total_frames: int,
        base_frac: float,
        span_frac: float,
        stage_prefix: str,
    ) -> None:
        if self._is_cancelled():
            raise InterruptedError("Cancelled by user")
        full_cmd = cmd + ["-progress", "pipe:1", "-nostats"]
        proc = subprocess.Popen(
            full_cmd,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            encoding="utf-8",
            errors="replace",
            **subprocess_kwargs(),
        )
        self._set_proc(proc)
        stderr_lines: List[str] = []

        def _drain_stderr() -> None:
            assert proc.stderr is not None
            for line in proc.stderr:
                stderr_lines.append(line.rstrip())
                if len(stderr_lines) > 40:
                    stderr_lines.pop(0)

        err_thread = threading.Thread(target=_drain_stderr, daemon=True)
        err_thread.start()

        start_t = time.monotonic()
        done_frames = 0
        cur_fps = 0.0
        try:
            assert proc.stdout is not None
            for line in proc.stdout:
                if self._is_cancelled():
                    break
                line = line.strip()
                if line.startswith("frame="):
                    try:
                        done_frames = int(line.split("=", 1)[1].strip())
                    except ValueError:
                        pass
                elif line.startswith("fps="):
                    try:
                        cur_fps = float(line.split("=", 1)[1].strip())
                    except ValueError:
                        pass
                elif line.startswith("progress="):
                    elapsed = max(0.001, time.monotonic() - start_t)
                    if cur_fps <= 0.1 and done_frames > 0:
                        cur_fps = done_frames / elapsed
                    if total_frames > 0:
                        sub_frac = min(1.0, done_frames / total_frames)
                        eta = max(0.0, (total_frames - done_frames) / cur_fps) if cur_fps > 0.1 else 0.0
                    else:
                        sub_frac = 0.0
                        eta = 0.0
                    self._emit(
                        base_frac + sub_frac * span_frac,
                        stage_prefix,
                        done=done_frames,
                        total=total_frames,
                        fps=cur_fps,
                        eta=eta,
                    )
            proc.wait()
            err_thread.join(timeout=2.0)
        finally:
            self._set_proc(None)

        if self._is_cancelled():
            raise InterruptedError("Cancelled by user")
        if proc.returncode != 0:
            tail = " | ".join(stderr_lines[-4:])
            raise RuntimeError(f"{stage_prefix} failed: {tail or f'exit {proc.returncode}'}")

    def _run_esrgan_pipeline(self, ffmpeg_exe: str, out_path: Path) -> None:
        esrgan_exe = find_esrgan_exe()
        if not esrgan_exe or not is_esrgan_cached():
            esrgan_exe = download_esrgan_bundle(
                cancel_check=self._is_cancelled,
                on_progress=lambda pct, msg: self._emit(0.01 + (pct / 100.0) * 0.12, msg),
            )

        TEMP_ROOT_DIR.mkdir(parents=True, exist_ok=True)
        work_dir = Path(tempfile.mkdtemp(prefix=f"ux_{self.job.job_id[:8]}_", dir=str(TEMP_ROOT_DIR)))
        in_dir = work_dir / "input_frames"
        out_dir = work_dir / "output_frames"
        in_dir.mkdir(parents=True, exist_ok=True)
        out_dir.mkdir(parents=True, exist_ok=True)

        try:
            est_total = max(1, int(round(self.job.duration_s * self.job.fps))) if self.job.duration_s > 0 else 0
            # Step 1: Extract lossless frames
            self._emit(0.14, "Extracting lossless frames...", 0, est_total)
            extract_cmd = [
                ffmpeg_exe, "-y", "-hide_banner", "-loglevel", "error",
                "-i", self.job.source_path,
                "-fps_mode", "passthrough",
                str(in_dir / "frame_%08d.png"),
            ]
            # Fallback compatibility for older ffmpeg versions lacking -fps_mode
            try:
                self._run_process_check(extract_cmd, "Frame extraction")
            except RuntimeError as exc:
                if "fps_mode" in str(exc):
                    extract_cmd_legacy = [
                        ffmpeg_exe, "-y", "-hide_banner", "-loglevel", "error",
                        "-i", self.job.source_path,
                        "-vsync", "0",
                        str(in_dir / "frame_%08d.png"),
                    ]
                    self._run_process_check(extract_cmd_legacy, "Frame extraction")
                else:
                    raise

            total_frames = len(list(in_dir.glob("frame_*.png")))
            if total_frames <= 0:
                raise RuntimeError("No video frames could be extracted from source video.")

            # Step 2: Run Real-ESRGAN NCNN Vulkan on GPU
            native_scale = self.job.scale if self.job.model == "realesr-animevideov3" else 4
            esrgan_cmd = [
                str(esrgan_exe),
                "-i", str(in_dir),
                "-o", str(out_dir),
                "-n", self.job.model,
                "-s", str(native_scale),
                "-f", "png",
                "-m", str(esrgan_exe.parent / "models"),
            ]
            self._emit(0.20, f"GPU upscaling ({self.job.model})...", 0, total_frames)
            proc = subprocess.Popen(
                esrgan_cmd,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                encoding="utf-8",
                errors="replace",
                cwd=str(esrgan_exe.parent),
                **subprocess_kwargs(),
            )
            self._set_proc(proc)
            stderr_lines: List[str] = []

            def _drain() -> None:
                assert proc.stderr is not None
                for line in proc.stderr:
                    stderr_lines.append(line.rstrip())
                    if len(stderr_lines) > 40:
                        stderr_lines.pop(0)

            t_err = threading.Thread(target=_drain, daemon=True)
            t_err.start()

            start_t = time.monotonic()
            try:
                while proc.poll() is None:
                    if self._is_cancelled():
                        self.cancel()
                        break
                    done = len(list(out_dir.glob("frame_*.png")))
                    elapsed = max(0.001, time.monotonic() - start_t)
                    cur_fps = done / elapsed if done > 0 else 0.0
                    eta = max(0.0, (total_frames - done) / cur_fps) if cur_fps > 0.05 else 0.0
                    sub = min(1.0, done / max(1, total_frames))
                    self._emit(
                        0.20 + sub * 0.60,
                        f"Real-ESRGAN Vulkan GPU ({self.job.model})",
                        done=done,
                        total=total_frames,
                        fps=cur_fps,
                        eta=eta,
                    )
                    time.sleep(0.25)
                proc.wait()
                t_err.join(timeout=2.0)
            finally:
                self._set_proc(None)

            if self._is_cancelled():
                raise InterruptedError("Cancelled by user")
            if proc.returncode != 0:
                tail = " | ".join(stderr_lines[-4:])
                raise RuntimeError(f"Real-ESRGAN Vulkan failed: {tail or f'exit {proc.returncode}'}")

            out_count = len(list(out_dir.glob("frame_*.png")))
            if out_count <= 0:
                raise RuntimeError("Real-ESRGAN Vulkan produced 0 frames. Check Vulkan GPU drivers.")

            # Step 3: Re-encode with exact FPS, BT.709 color metadata, and verbatim audio passthrough
            self._emit(0.81, "Encoding final MP4 with BT.709 + original audio...", 0, total_frames)
            vf = (
                f"scale={self.job.target_w}:{self.job.target_h}:flags=lanczos+accurate_rnd"
            )
            if self.job.profile == "low_light":
                vf = f"hqdn3d=1.8:1.4:2.5:2.0,{vf}"

            def build_reencode(use_audio_copy: bool) -> List[str]:
                cmd = [
                    ffmpeg_exe, "-y", "-hide_banner",
                    "-framerate", f"{self.job.fps:.6f}",
                    "-i", str(out_dir / "frame_%08d.png"),
                ]
                if self.job.has_audio:
                    cmd += ["-i", self.job.source_path, "-map", "0:v:0", "-map", "1:a?"]
                else:
                    cmd += ["-map", "0:v:0"]
                cmd += ["-vf", vf]
                cmd += self._build_encode_args()
                cmd += self._bt709_args()
                cmd += self._audio_args_copy() if use_audio_copy else self._audio_args_aac()
                cmd += ["-movflags", "+faststart", str(out_path)]
                return cmd

            try:
                self._run_ffmpeg_with_progress(
                    build_reencode(True),
                    total_frames=total_frames,
                    base_frac=0.81,
                    span_frac=0.18,
                    stage_prefix="Encoding final MP4",
                )
            except RuntimeError:
                if self.job.has_audio and not self._is_cancelled():
                    self._emit(0.82, "Retrying mux with AAC audio fallback...", 0, total_frames)
                    self._run_ffmpeg_with_progress(
                        build_reencode(False),
                        total_frames=total_frames,
                        base_frac=0.82,
                        span_frac=0.17,
                        stage_prefix="Encoding final MP4 (AAC)",
                    )
                else:
                    raise
        finally:
            shutil.rmtree(work_dir, ignore_errors=True)

    def _run_ffmpeg_fast_pipeline(self, ffmpeg_exe: str, out_path: Path) -> None:
        total_frames = max(1, int(round(self.job.duration_s * self.job.fps))) if self.job.duration_s > 0 else 0
        vf = self._profile_filter_chain(ffmpeg_exe, include_scale=True)

        def build_cmd(use_audio_copy: bool) -> List[str]:
            cmd = [
                ffmpeg_exe, "-y", "-hide_banner",
                "-i", self.job.source_path,
                "-map", "0:v:0",
            ]
            if self.job.has_audio:
                cmd += ["-map", "0:a?"]
            cmd += ["-vf", vf]
            cmd += self._build_encode_args()
            cmd += self._bt709_args()
            cmd += self._audio_args_copy() if use_audio_copy else self._audio_args_aac()
            cmd += ["-movflags", "+faststart", str(out_path)]
            return cmd

        self._emit(0.02, "FFmpeg Fast-AI (Lanczos + CAS)...", 0, total_frames)
        try:
            self._run_ffmpeg_with_progress(
                build_cmd(True),
                total_frames=total_frames,
                base_frac=0.02,
                span_frac=0.96,
                stage_prefix="FFmpeg Fast-AI upscaling",
            )
        except RuntimeError:
            if self.job.has_audio and not self._is_cancelled():
                self._emit(0.05, "Retrying with AAC audio fallback...", 0, total_frames)
                self._run_ffmpeg_with_progress(
                    build_cmd(False),
                    total_frames=total_frames,
                    base_frac=0.05,
                    span_frac=0.93,
                    stage_prefix="FFmpeg Fast-AI (AAC)",
                )
            else:
                raise

    def run(self) -> None:
        out_path: Optional[Path] = None
        try:
            ffmpeg_exe = find_ffmpeg_exe()
            if not ffmpeg_exe:
                raise RuntimeError("FFmpeg binary not available. Reinstall imageio-ffmpeg.")

            stem = Path(self.job.source_path).stem
            tag = self.job.model if self.job.engine == ENGINE_ESRGAN else "fastai"
            out_path = unique_output_path(Path(self.job.output_dir), stem, self.job.scale, tag)

            if self.job.engine == ENGINE_ESRGAN:
                self._run_esrgan_pipeline(ffmpeg_exe, out_path)
            else:
                self._run_ffmpeg_fast_pipeline(ffmpeg_exe, out_path)

            if self._is_cancelled():
                raise InterruptedError("Cancelled by user")
            if not out_path.exists() or out_path.stat().st_size == 0:
                raise RuntimeError("Output MP4 file was not created or is empty.")

            self._emit(1.0, "Completed", self.job.total_frames, self.job.total_frames, 0.0, 0.0)
            self.completed.emit(self.job.job_id, str(out_path), out_path.stat().st_size)
        except InterruptedError:
            if out_path and out_path.exists():
                out_path.unlink(missing_ok=True)
            self.failed.emit(self.job.job_id, "Cancelled by user", True)
        except Exception as exc:
            if out_path and out_path.exists():
                out_path.unlink(missing_ok=True)
            self.failed.emit(self.job.job_id, str(exc), False)


# ---------------------------------------------------------------------------
# Custom Aurora Glass / AMOLED Ghost UI Components
# ---------------------------------------------------------------------------

class AmbientCanvas(QWidget):
    """Smooth painted Aurora Glass or AMOLED Ghost backdrop with live video ambient tint."""

    def __init__(self, parent=None) -> None:
        super().__init__(parent)
        self._theme = THEME_AURORA
        self._ambient_p = QColor("#5A3FA3")
        self._ambient_s = QColor("#C98CA7")
        self._has_video_tint = False

    def set_theme(self, theme: str) -> None:
        self._theme = theme
        self.update()

    def set_ambient_colors(self, primary: str, secondary: str, active: bool = True) -> None:
        p = QColor(primary)
        s = QColor(secondary)
        if p.isValid():
            self._ambient_p = p
        if s.isValid():
            self._ambient_s = s
        self._has_video_tint = active
        self.update()

    def paintEvent(self, event) -> None:
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)
        w = self.width()
        h = self.height()

        if self._theme == THEME_AMOLED:
            painter.fillRect(self.rect(), QColor("#000000"))
            if self._has_video_tint:
                g1 = QRadialGradient(w * 0.28, h * 0.18, max(w, h) * 0.55)
                c1 = QColor(self._ambient_p)
                c1.setAlpha(40)
                g1.setColorAt(0.0, c1)
                g1.setColorAt(1.0, QColor(0, 0, 0, 0))
                painter.fillRect(self.rect(), g1)
                g2 = QRadialGradient(w * 0.85, h * 0.82, max(w, h) * 0.50)
                c2 = QColor(self._ambient_s)
                c2.setAlpha(28)
                g2.setColorAt(0.0, c2)
                g2.setColorAt(1.0, QColor(0, 0, 0, 0))
                painter.fillRect(self.rect(), g2)
        else:
            base = QLinearGradient(0, 0, w, h)
            base.setColorAt(0.0, QColor("#140D28"))
            base.setColorAt(0.55, QColor("#211542"))
            base.setColorAt(1.0, QColor("#2B1B52"))
            painter.fillRect(self.rect(), base)

            # Soft violet / dynamic primary glow top-left
            g1 = QRadialGradient(w * 0.22, h * 0.16, max(w, h) * 0.62)
            c1 = QColor(self._ambient_p if self._has_video_tint else "#4D348E")
            c1.setAlpha(85 if self._has_video_tint else 78)
            g1.setColorAt(0.0, c1)
            g1.setColorAt(1.0, QColor(20, 13, 40, 0))
            painter.fillRect(self.rect(), g1)

            # Soft rose-gold / dynamic secondary glow top-right
            g2 = QRadialGradient(w * 0.88, h * 0.12, max(w, h) * 0.48)
            c2 = QColor(self._ambient_s if self._has_video_tint else "#C98CA7")
            c2.setAlpha(58 if self._has_video_tint else 46)
            g2.setColorAt(0.0, c2)
            g2.setColorAt(1.0, QColor(20, 13, 40, 0))
            painter.fillRect(self.rect(), g2)

            # Gentle periwinkle atmospheric glow bottom-center
            g3 = QRadialGradient(w * 0.56, h * 0.94, max(w, h) * 0.52)
            g3.setColorAt(0.0, QColor(89, 66, 145, 56))
            g3.setColorAt(1.0, QColor(20, 13, 40, 0))
            painter.fillRect(self.rect(), g3)


class HeroBannerWidget(QWidget):
    """Full-width rounded hero banner with unobstructed character face & top-left wordmark."""

    def __init__(self, parent=None) -> None:
        super().__init__(parent)
        self.setMinimumHeight(210)
        self.setMaximumHeight(238)
        self._pixmap: Optional[QPixmap] = None
        self._ambient_p = QColor("#4D348E")
        self._ambient_s = QColor("#C98CA7")
        self._load_artwork()

    def _load_artwork(self) -> None:
        for rel in (
            "assets/upscalex_hero_bg.png",
            "assets/upscalex_hero_bg.webp",
            "app/src/main/res/drawable-land-nodpi/upscalex_hero_bg.webp",
            "app/src/main/res/drawable-nodpi/upscalex_hero_bg.webp",
        ):
            p = resource_path(rel)
            if p.exists():
                pm = QPixmap(str(p))
                if not pm.isNull():
                    self._pixmap = pm
                    break

    def set_ambient(self, primary: str, secondary: str) -> None:
        p, s = QColor(primary), QColor(secondary)
        if p.isValid():
            self._ambient_p = p
        if s.isValid():
            self._ambient_s = s
        self.update()

    def paintEvent(self, event) -> None:
        painter = QPainter(self)
        painter.setRenderHint(QPainter.RenderHint.Antialiasing)
        painter.setRenderHint(QPainter.RenderHint.SmoothPixmapTransform)

        rect = QRectF(self.rect()).adjusted(0.5, 0.5, -0.5, -0.5)
        clip = QPainterPath()
        clip.addRoundedRect(rect, 24, 24)
        painter.setClipPath(clip)

        # Base ambient backdrop
        bg = QLinearGradient(0, 0, self.width(), self.height())
        bg.setColorAt(0.0, QColor("#181031"))
        bg.setColorAt(0.6, self._ambient_p.darker(180))
        bg.setColorAt(1.0, QColor("#100B20"))
        painter.fillRect(self.rect(), bg)

        if self._pixmap and not self._pixmap.isNull():
            # Keep character anchored cleanly on the right/center so top-left title never overlaps her face
            scaled = self._pixmap.scaled(
                self.size(),
                Qt.AspectRatioMode.KeepAspectRatioByExpanding,
                Qt.TransformationMode.SmoothTransformation,
            )
            sx = (scaled.width() - self.width()) // 2
            # Favor top-upper framing so head, eyes, and face remain fully visible
            sy = max(0, int((scaled.height() - self.height()) * 0.14))
            painter.drawPixmap(0, 0, scaled, sx, sy, self.width(), self.height())

        # Smooth left-to-right scrim for crisp wordmark readability while leaving right artwork bright
        left_scrim = QLinearGradient(0, 0, self.width() * 0.66, 0)
        left_scrim.setColorAt(0.0, QColor(14, 9, 29, 232))
        left_scrim.setColorAt(0.58, QColor(16, 10, 34, 152))
        left_scrim.setColorAt(1.0, QColor(16, 10, 34, 0))
        painter.fillRect(self.rect(), left_scrim)

        # Soft bottom scrim for seamless grounding
        bot_scrim = QLinearGradient(0, self.height() * 0.55, 0, self.height())
        bot_scrim.setColorAt(0.0, QColor(16, 10, 34, 0))
        bot_scrim.setColorAt(1.0, QColor(16, 10, 34, 195))
        painter.fillRect(self.rect(), bot_scrim)

        # Stylized wordmark & subtitle cleanly in top-left above/beside the character
        painter.setPen(QColor("#FFFFFF"))
        title_font = QFont("Segoe UI", 28, QFont.Weight.Bold)
        title_font.setLetterSpacing(QFont.SpacingType.AbsoluteSpacing, -0.5)
        painter.setFont(title_font)
        painter.drawText(30, 64, APP_NAME)

        # Accent pill tag
        pill_rect = QRectF(30, 82, 198, 28)
        painter.setBrush(QColor(255, 255, 255, 34))
        painter.setPen(QPen(QColor(255, 255, 255, 72), 1.0))
        painter.drawRoundedRect(pill_rect, 14, 14)
        painter.setPen(QColor("#F3EEFF"))
        badge_font = QFont("Segoe UI", 9, QFont.Weight.DemiBold)
        painter.setFont(badge_font)
        painter.drawText(pill_rect, Qt.AlignmentFlag.AlignCenter, "4x Video Upscaling • GPU Studio")

        painter.setPen(QColor(240, 236, 255, 212))
        sub_font = QFont("Segoe UI", 11)
        painter.setFont(sub_font)
        painter.drawText(
            QRectF(30, 124, 410, 60),
            Qt.AlignmentFlag.AlignLeft | Qt.TextFlag.TextWordWrap,
            "Real-ESRGAN Vulkan GPU + FFmpeg Fast-AI.\nTrue 2x & 4x output, BT.709 color, zero audio loss.",
        )

        # Hairline outer border
        painter.setClipping(False)
        painter.setBrush(Qt.BrushStyle.NoBrush)
        painter.setPen(QPen(QColor(255, 255, 255, 48), 1.0))
        painter.drawRoundedRect(rect, 24, 24)


class VideoDropZone(QFrame):
    """Drag-and-drop + click-to-browse zone strictly accepting video files."""

    video_dropped = Signal(str)
    browse_clicked = Signal()

    def __init__(self, parent=None) -> None:
        super().__init__(parent)
        self.setAcceptDrops(True)
        self.setObjectName("dropZone")
        self.setCursor(Qt.CursorShape.PointingHandCursor)
        self._dragging = False
        self.setMinimumHeight(92)

        layout = QHBoxLayout(self)
        layout.setContentsMargins(20, 16, 20, 16)
        layout.setSpacing(14)

        self.icon_label = QLabel("▶")
        self.icon_label.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.icon_label.setFixedSize(46, 46)
        self.icon_label.setObjectName("dropIcon")
        layout.addWidget(self.icon_label)

        text_col = QVBoxLayout()
        text_col.setSpacing(2)
        self.title_label = QLabel("Drop a video here or click Browse")
        self.title_label.setObjectName("dropTitle")
        self.sub_label = QLabel("MP4, MKV, MOV, WEBM • Zero watermark • Zero duration limit")
        self.sub_label.setObjectName("mutedText")
        text_col.addWidget(self.title_label)
        text_col.addWidget(self.sub_label)
        layout.addLayout(text_col, 1)

        self.browse_btn = QPushButton("Browse Video")
        self.browse_btn.setObjectName("primaryPillBtn")
        self.browse_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.browse_btn.clicked.connect(self.browse_clicked.emit)
        layout.addWidget(self.browse_btn)

    def mousePressEvent(self, event) -> None:
        if event.button() == Qt.MouseButton.LeftButton:
            self.browse_clicked.emit()
        super().mousePressEvent(event)

    def dragEnterEvent(self, event: QDragEnterEvent) -> None:
        if event.mimeData().hasUrls():
            for url in event.mimeData().urls():
                if Path(url.toLocalFile()).suffix.lower() in SUPPORTED_VIDEO_EXTS:
                    event.acceptProposedAction()
                    self.setProperty("dragActive", True)
                    self.style().unpolish(self)
                    self.style().polish(self)
                    return
        event.ignore()

    def dragLeaveEvent(self, event) -> None:
        self.setProperty("dragActive", False)
        self.style().unpolish(self)
        self.style().polish(self)
        super().dragLeaveEvent(event)

    def dropEvent(self, event: QDropEvent) -> None:
        self.setProperty("dragActive", False)
        self.style().unpolish(self)
        self.style().polish(self)
        for url in event.mimeData().urls():
            p = url.toLocalFile()
            if p and Path(p).suffix.lower() in SUPPORTED_VIDEO_EXTS:
                self.video_dropped.emit(p)
                event.acceptProposedAction()
                return
        event.ignore()


def make_glass_card(object_name: str = "glassCard") -> QFrame:
    card = QFrame()
    card.setObjectName(object_name)
    return card


def build_stylesheet(theme: str, accent_border: str = "rgba(255,255,255,0.22)") -> str:
    is_amoled = theme == THEME_AMOLED
    card_bg = "rgba(255, 255, 255, 0.055)" if is_amoled else "rgba(255, 255, 255, 0.075)"
    card_hover = "rgba(255, 255, 255, 0.095)" if is_amoled else "rgba(255, 255, 255, 0.115)"
    border_col = "rgba(255, 255, 255, 0.15)" if is_amoled else "rgba(255, 255, 255, 0.19)"
    rail_bg = "rgba(10, 10, 12, 0.86)" if is_amoled else "rgba(18, 12, 36, 0.62)"
    active_pill_text = "#09090B" if is_amoled else "#1A1132"
    dialog_bg = "#0A0A0D" if is_amoled else "#16102B"
    input_bg = "rgba(255, 255, 255, 0.06)"

    return f"""
        QWidget {{
            color: #F4F1FF;
            font-family: "Segoe UI", sans-serif;
            font-size: 13px;
            background: transparent;
        }}
        QScrollArea, QScrollArea > QWidget > QWidget {{
            background: transparent;
            border: none;
        }}
        QScrollBar:vertical {{
            background: transparent;
            width: 8px;
            margin: 4px 0;
        }}
        QScrollBar::handle:vertical {{
            background: rgba(255, 255, 255, 0.22);
            border-radius: 4px;
            min-height: 28px;
        }}
        QScrollBar::handle:vertical:hover {{
            background: rgba(255, 255, 255, 0.36);
        }}
        QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical {{
            height: 0;
        }}
        QFrame#navRail {{
            background: {rail_bg};
            border-right: 1px solid {border_col};
        }}
        QLabel#brandTitle {{
            font-size: 16px;
            font-weight: 700;
            color: #FFFFFF;
        }}
        QLabel#brandSub {{
            font-size: 11px;
            color: rgba(235, 229, 255, 0.62);
        }}
        QLabel#pageTitle {{
            font-size: 24px;
            font-weight: 700;
            color: #FFFFFF;
        }}
        QLabel#sectionLabel {{
            font-size: 11px;
            font-weight: 700;
            color: rgba(214, 200, 255, 0.78);
            letter-spacing: 0.8px;
        }}
        QLabel#mutedText {{
            font-size: 12px;
            color: rgba(230, 224, 248, 0.68);
        }}
        QLabel#resHighlight {{
            font-size: 16px;
            font-weight: 700;
            color: #FFFFFF;
        }}
        QLabel#dropTitle {{
            font-size: 14px;
            font-weight: 600;
            color: #FFFFFF;
        }}
        QLabel#dropIcon {{
            background: rgba(255, 255, 255, 0.14);
            border: 1px solid rgba(255, 255, 255, 0.28);
            border-radius: 14px;
            font-size: 18px;
            color: #FFFFFF;
        }}
        QFrame#glassCard {{
            background: {card_bg};
            border: 1px solid {border_col};
            border-radius: 22px;
        }}
        QFrame#activeJobCard {{
            background: rgba(255, 255, 255, 0.10);
            border: 1px solid {accent_border};
            border-radius: 22px;
        }}
        QFrame#bannerCard {{
            background: rgba(201, 140, 167, 0.16);
            border: 1px solid rgba(255, 220, 232, 0.36);
            border-radius: 18px;
        }}
        QFrame#dropZone {{
            background: {card_bg};
            border: 1px dashed rgba(255, 255, 255, 0.30);
            border-radius: 20px;
        }}
        QFrame#dropZone:hover, QFrame#dropZone[dragActive="true"] {{
            background: {card_hover};
            border: 1px dashed #FFFFFF;
        }}
        QPushButton#navBtn {{
            background: transparent;
            color: rgba(240, 235, 255, 0.78);
            border: 1px solid transparent;
            border-radius: 18px;
            padding: 10px 14px;
            text-align: left;
            font-size: 13px;
            font-weight: 600;
        }}
        QPushButton#navBtn:hover {{
            background: rgba(255, 255, 255, 0.08);
            color: #FFFFFF;
        }}
        QPushButton#navBtn[active="true"] {{
            background: #FFFFFF;
            color: {active_pill_text};
            border: 1px solid #FFFFFF;
        }}
        QPushButton#primaryPillBtn {{
            background: #FFFFFF;
            color: {active_pill_text};
            border: none;
            border-radius: 20px;
            padding: 10px 22px;
            font-size: 13px;
            font-weight: 700;
        }}
        QPushButton#primaryPillBtn:hover {{
            background: #F1ECFF;
        }}
        QPushButton#primaryPillBtn:disabled {{
            background: rgba(255, 255, 255, 0.24);
            color: rgba(255, 255, 255, 0.55);
        }}
        QPushButton#glassBtn {{
            background: rgba(255, 255, 255, 0.08);
            color: #FFFFFF;
            border: 1px solid {border_col};
            border-radius: 18px;
            padding: 8px 16px;
            font-weight: 600;
        }}
        QPushButton#glassBtn:hover {{
            background: rgba(255, 255, 255, 0.15);
            border-color: rgba(255, 255, 255, 0.34);
        }}
        QPushButton#segPill {{
            background: rgba(255, 255, 255, 0.07);
            color: rgba(244, 241, 255, 0.88);
            border: 1px solid rgba(255, 255, 255, 0.16);
            border-radius: 17px;
            padding: 8px 14px;
            font-weight: 600;
        }}
        QPushButton#segPill:hover {{
            background: rgba(255, 255, 255, 0.13);
        }}
        QPushButton#segPill[selected="true"] {{
            background: #FFFFFF;
            color: {active_pill_text};
            border: 1px solid #FFFFFF;
        }}
        QPushButton#segPill:disabled {{
            background: rgba(255, 255, 255, 0.03);
            color: rgba(255, 255, 255, 0.30);
            border-color: rgba(255, 255, 255, 0.08);
        }}
        QPushButton#dangerPill {{
            background: rgba(255, 255, 255, 0.09);
            color: #FFD6E0;
            border: 1px solid rgba(255, 190, 210, 0.35);
            border-radius: 16px;
            padding: 7px 14px;
            font-weight: 600;
        }}
        QPushButton#dangerPill:hover {{
            background: rgba(255, 190, 210, 0.22);
        }}
        QComboBox, QLineEdit {{
            background: {input_bg};
            border: 1px solid {border_col};
            border-radius: 14px;
            padding: 8px 12px;
            color: #FFFFFF;
        }}
        QComboBox:hover, QLineEdit:focus {{
            border-color: rgba(255, 255, 255, 0.42);
        }}
        QComboBox::drop-down {{
            border: none;
            width: 24px;
        }}
        QComboBox QAbstractItemView {{
            background: {dialog_bg};
            color: #FFFFFF;
            border: 1px solid {border_col};
            selection-background-color: rgba(255, 255, 255, 0.18);
        }}
        QProgressBar {{
            background: rgba(255, 255, 255, 0.12);
            border: none;
            border-radius: 4px;
            height: 8px;
            text-align: center;
        }}
        QProgressBar::chunk {{
            background: #FFFFFF;
            border-radius: 4px;
        }}
        QCheckBox {{
            spacing: 8px;
            color: #F4F1FF;
        }}
        QCheckBox::indicator {{
            width: 18px;
            height: 18px;
            border-radius: 5px;
            border: 1px solid rgba(255, 255, 255, 0.38);
            background: rgba(255, 255, 255, 0.06);
        }}
        QCheckBox::indicator:checked {{
            background: #FFFFFF;
            border-color: #FFFFFF;
        }}
        QDialog, QMessageBox {{
            background: {dialog_bg};
            color: #FFFFFF;
            border: 1px solid rgba(255, 255, 255, 0.22);
        }}
        QMenu {{
            background: {dialog_bg};
            color: #FFFFFF;
            border: 1px solid rgba(255, 255, 255, 0.20);
            border-radius: 10px;
            padding: 6px;
        }}
        QMenu::item {{
            padding: 6px 18px;
            border-radius: 6px;
        }}
        QMenu::item:selected {{
            background: rgba(255, 255, 255, 0.14);
        }}
    """


class PillGroup(QWidget):
    """Horizontal row of crisp frosted segmented pill buttons."""

    changed = Signal(str)

    def __init__(self, options: List[Tuple[str, str]], initial: str, parent=None) -> None:
        super().__init__(parent)
        self._value = initial
        self._buttons: Dict[str, QPushButton] = {}
        layout = QHBoxLayout(self)
        layout.setContentsMargins(0, 0, 0, 0)
        layout.setSpacing(8)
        for key, label in options:
            btn = QPushButton(label)
            btn.setObjectName("segPill")
            btn.setCursor(Qt.CursorShape.PointingHandCursor)
            btn.setProperty("selected", key == initial)
            btn.clicked.connect(lambda _=False, k=key: self.set_value(k, emit=True))
            layout.addWidget(btn, 1)
            self._buttons[key] = btn

    def value(self) -> str:
        return self._value

    def set_value(self, key: str, emit: bool = False) -> None:
        if key not in self._buttons:
            return
        self._value = key
        for k, btn in self._buttons.items():
            btn.setProperty("selected", k == key)
            btn.style().unpolish(btn)
            btn.style().polish(btn)
        if emit:
            self.changed.emit(key)

    def set_enabled_map(self, enabled: bool) -> None:
        for btn in self._buttons.values():
            btn.setEnabled(enabled)


# ---------------------------------------------------------------------------
# Main Application Window
# ---------------------------------------------------------------------------

class UpscaleXDesktopApp(QMainWindow):
    def __init__(self) -> None:
        super().__init__()
        self.setWindowTitle(f"{APP_NAME} — Video Upscaling Studio")
        self.resize(1160, 760)
        self.setMinimumSize(940, 640)

        self.app_icon = load_app_icon()
        self.setWindowIcon(self.app_icon)

        # Persistent state
        self.settings = self._load_settings()
        self.theme_mode: str = self.settings.get("theme", THEME_AURORA)
        if self.theme_mode not in (THEME_AURORA, THEME_AMOLED):
            self.theme_mode = THEME_AURORA
        self.output_dir: Path = Path(self.settings.get("output_dir") or str(get_default_output_dir()))
        self.minimize_to_tray: bool = bool(self.settings.get("minimize_to_tray", True))
        self.notifications_enabled: bool = bool(self.settings.get("notifications_enabled", True))

        self.selected_video: Optional[VideoInfo] = None
        self.jobs: List[UpscaleJob] = []
        self.history: List[HistoryEntry] = self._load_history()
        self.eclipse_config = EclipseConfig()
        self._active_worker: Optional[UpscaleWorker] = None
        self._probe_worker: Optional[ProbeWorker] = None
        self._esrgan_dl_worker: Optional[EsrganDownloadWorker] = None
        self._eclipse_worker: Optional[EclipseSyncWorker] = None
        self._update_worker: Optional[UpdateCheckWorker] = None
        self._force_quit = False
        self._last_tray_output_dir: Path = self.output_dir

        # Build UI shell
        self.ambient_canvas = AmbientCanvas()
        self.setCentralWidget(self.ambient_canvas)

        root_layout = QHBoxLayout(self.ambient_canvas)
        root_layout.setContentsMargins(0, 0, 0, 0)
        root_layout.setSpacing(0)

        self.nav_buttons: Dict[str, QPushButton] = {}
        root_layout.addWidget(self._build_nav_rail())

        self.pages = QStackedWidget()
        root_layout.addWidget(self.pages, 1)

        self.pages.addWidget(self._build_home_page())
        self.pages.addWidget(self._build_queue_page())
        self.pages.addWidget(self._build_history_page())
        self.pages.addWidget(self._build_settings_page())
        self.pages.addWidget(self._build_about_page())

        self._apply_theme()
        self._setup_tray()
        self._switch_page("home")
        self._refresh_queue_ui()
        self._refresh_history_ui()
        self._refresh_esrgan_status()

        # Startup Eclipse Core sync (non-blocking)
        QTimer.singleShot(250, self._sync_eclipse_core)

    # -- Persistence --------------------------------------------------------

    def _load_settings(self) -> dict:
        try:
            if SETTINGS_FILE.exists():
                return json.loads(SETTINGS_FILE.read_text(encoding="utf-8"))
        except Exception:
            pass
        return {}

    def _save_settings(self) -> None:
        self.settings.update(
            {
                "theme": self.theme_mode,
                "output_dir": str(self.output_dir),
                "minimize_to_tray": self.minimize_to_tray,
                "notifications_enabled": self.notifications_enabled,
            }
        )
        try:
            SETTINGS_FILE.write_text(json.dumps(self.settings, indent=2), encoding="utf-8")
        except Exception:
            pass

    def _load_history(self) -> List[HistoryEntry]:
        try:
            if HISTORY_FILE.exists():
                raw = json.loads(HISTORY_FILE.read_text(encoding="utf-8"))
                if isinstance(raw, list):
                    return [HistoryEntry.from_dict(x) for x in raw if isinstance(x, dict)]
        except Exception:
            pass
        return []

    def _save_history(self) -> None:
        try:
            HISTORY_FILE.write_text(
                json.dumps([asdict(x) for x in self.history[:200]], indent=2),
                encoding="utf-8",
            )
        except Exception:
            pass

    # -- Theme --------------------------------------------------------------

    def _apply_theme(self, accent_hex: Optional[str] = None) -> None:
        self.ambient_canvas.set_theme(self.theme_mode)
        border_css = "rgba(255,255,255,0.34)"
        if accent_hex:
            c = QColor(accent_hex)
            if c.isValid():
                border_css = f"rgba({c.red()},{c.green()},{c.blue()},0.68)"
        self.setStyleSheet(build_stylesheet(self.theme_mode, border_css))
        if hasattr(self, "theme_pills"):
            self.theme_pills.set_value(self.theme_mode, emit=False)
        if hasattr(self, "quick_theme_btn"):
            self.quick_theme_btn.setText(
                "Aurora Glass" if self.theme_mode == THEME_AURORA else "AMOLED Ghost"
            )

    def _set_theme(self, theme: str) -> None:
        if theme not in (THEME_AURORA, THEME_AMOLED):
            return
        self.theme_mode = theme
        self._save_settings()
        accent = self.selected_video.ambient_secondary if self.selected_video else None
        self._apply_theme(accent)

    def _toggle_theme(self) -> None:
        self._set_theme(THEME_AMOLED if self.theme_mode == THEME_AURORA else THEME_AURORA)

    # -- System Tray & Notifications ----------------------------------------

    def _setup_tray(self) -> None:
        self.tray_icon: Optional[QSystemTrayIcon] = None
        if not QSystemTrayIcon.isSystemTrayAvailable():
            return
        tray = QSystemTrayIcon(self.app_icon, self)
        tray.setToolTip(APP_NAME)
        menu = QMenu()
        act_show = menu.addAction("Show Studio")
        act_show.triggered.connect(self._restore_from_tray)
        act_out = menu.addAction("Open Output Folder")
        act_out.triggered.connect(lambda: open_path_in_os(self._last_tray_output_dir))
        menu.addSeparator()
        act_quit = menu.addAction("Quit")
        act_quit.triggered.connect(self._quit_app)
        tray.setContextMenu(menu)
        tray.activated.connect(self._on_tray_activated)
        tray.messageClicked.connect(lambda: open_path_in_os(self._last_tray_output_dir))
        tray.show()
        self.tray_icon = tray

    def _on_tray_activated(self, reason) -> None:
        if reason in (
            QSystemTrayIcon.ActivationReason.Trigger,
            QSystemTrayIcon.ActivationReason.DoubleClick,
        ):
            self._restore_from_tray()

    def _restore_from_tray(self) -> None:
        self.showNormal()
        self.raise_()
        self.activateWindow()

    def _notify(self, title: str, message: str, folder: Optional[Path] = None) -> None:
        if folder is not None:
            self._last_tray_output_dir = folder
        if self.notifications_enabled and self.tray_icon is not None:
            self.tray_icon.showMessage(
                title,
                message,
                QSystemTrayIcon.MessageIcon.Information,
                5000,
            )

    def _quit_app(self) -> None:
        if self._active_worker is not None and self._active_worker.isRunning():
            reply = QMessageBox.question(
                self,
                "Upscale In Progress",
                "A video is currently upscaling. Cancel it and quit UpscaleX Pro?",
                QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
                QMessageBox.StandardButton.No,
            )
            if reply != QMessageBox.StandardButton.Yes:
                return
            self._active_worker.cancel()
            self._active_worker.wait(2500)
        self._force_quit = True
        if self.tray_icon is not None:
            self.tray_icon.hide()
        QApplication.quit()

    def closeEvent(self, event) -> None:
        if (
            not self._force_quit
            and self.minimize_to_tray
            and self._active_worker is not None
            and self._active_worker.isRunning()
            and self.tray_icon is not None
        ):
            event.ignore()
            self.hide()
            self._notify(
                APP_NAME,
                "UpscaleX Pro is still upscaling in background. Click the tray icon to return.",
                self.output_dir,
            )
            return
        if self._active_worker is not None and self._active_worker.isRunning():
            self._active_worker.cancel()
            self._active_worker.wait(2500)
        if self.tray_icon is not None:
            self.tray_icon.hide()
        super().closeEvent(event)

    # -- Navigation Rail ----------------------------------------------------

    def _build_nav_rail(self) -> QWidget:
        rail = QFrame()
        rail.setObjectName("navRail")
        rail.setFixedWidth(220)

        layout = QVBoxLayout(rail)
        layout.setContentsMargins(16, 20, 16, 18)
        layout.setSpacing(8)

        # Brand mark
        brand_row = QHBoxLayout()
        brand_row.setSpacing(10)
        icon_lbl = QLabel()
        icon_lbl.setPixmap(self.app_icon.pixmap(38, 38))
        icon_lbl.setFixedSize(38, 38)
        brand_row.addWidget(icon_lbl)

        brand_text = QVBoxLayout()
        brand_text.setSpacing(0)
        lbl_name = QLabel(APP_NAME)
        lbl_name.setObjectName("brandTitle")
        lbl_ver = QLabel(f"Desktop • v{APP_VERSION}")
        lbl_ver.setObjectName("brandSub")
        brand_text.addWidget(lbl_name)
        brand_text.addWidget(lbl_ver)
        brand_row.addLayout(brand_text, 1)
        layout.addLayout(brand_row)

        layout.addSpacing(18)

        items = [
            ("home", "  Home"),
            ("queue", "  Queue"),
            ("history", "  History"),
            ("settings", "  Settings"),
            ("about", "  About"),
        ]
        for key, label in items:
            btn = QPushButton(label)
            btn.setObjectName("navBtn")
            btn.setCursor(Qt.CursorShape.PointingHandCursor)
            btn.setMinimumHeight(42)
            btn.clicked.connect(lambda _=False, k=key: self._switch_page(k))
            layout.addWidget(btn)
            self.nav_buttons[key] = btn

        layout.addStretch(1)

        # Bottom quick theme switch + Eclipse Core status
        self.eclipse_rail_lbl = QLabel("Eclipse Core: Connecting...")
        self.eclipse_rail_lbl.setObjectName("brandSub")
        layout.addWidget(self.eclipse_rail_lbl)

        self.quick_theme_btn = QPushButton("Aurora Glass")
        self.quick_theme_btn.setObjectName("glassBtn")
        self.quick_theme_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.quick_theme_btn.clicked.connect(self._toggle_theme)
        layout.addWidget(self.quick_theme_btn)

        return rail

    def _switch_page(self, key: str) -> None:
        idx_map = {"home": 0, "queue": 1, "history": 2, "settings": 3, "about": 4}
        self.pages.setCurrentIndex(idx_map.get(key, 0))
        for k, btn in self.nav_buttons.items():
            btn.setProperty("active", k == key)
            btn.style().unpolish(btn)
            btn.style().polish(btn)
        self._update_queue_nav_label()

    def _update_queue_nav_label(self) -> None:
        active_or_pending = sum(1 for j in self.jobs if j.status in ("Queued", "Processing"))
        if "queue" in self.nav_buttons:
            self.nav_buttons["queue"].setText(
                f"  Queue ({active_or_pending})" if active_or_pending > 0 else "  Queue"
            )

    def _wrap_scroll(self, content: QWidget) -> QScrollArea:
        area = QScrollArea()
        area.setWidgetResizable(True)
        area.setFrameShape(QFrame.Shape.NoFrame)
        area.setWidget(content)
        return area

    # -- Home Page ----------------------------------------------------------

    def _build_home_page(self) -> QWidget:
        content = QWidget()
        layout = QVBoxLayout(content)
        layout.setContentsMargins(24, 20, 24, 28)
        layout.setSpacing(16)

        # Eclipse Core announcement banner (hidden unless enabled remotely)
        self.banner_card = make_glass_card("bannerCard")
        banner_lay = QHBoxLayout(self.banner_card)
        banner_lay.setContentsMargins(16, 12, 16, 12)
        b_text_col = QVBoxLayout()
        b_text_col.setSpacing(2)
        self.banner_title_lbl = QLabel("")
        self.banner_title_lbl.setStyleSheet("font-weight: 700; color: #FFFFFF;")
        self.banner_msg_lbl = QLabel("")
        self.banner_msg_lbl.setObjectName("mutedText")
        self.banner_msg_lbl.setWordWrap(True)
        b_text_col.addWidget(self.banner_title_lbl)
        b_text_col.addWidget(self.banner_msg_lbl)
        banner_lay.addLayout(b_text_col, 1)
        self.banner_link_btn = QPushButton("Open Link")
        self.banner_link_btn.setObjectName("glassBtn")
        self.banner_link_btn.clicked.connect(self._open_banner_url)
        banner_lay.addWidget(self.banner_link_btn)
        self.banner_card.setVisible(False)
        layout.addWidget(self.banner_card)

        # Full-width Hero Banner
        self.hero_banner = HeroBannerWidget()
        layout.addWidget(self.hero_banner)

        # Drag-and-Drop Zone
        self.drop_zone = VideoDropZone()
        self.drop_zone.video_dropped.connect(self._load_video_path)
        self.drop_zone.browse_clicked.connect(self._browse_video)
        layout.addWidget(self.drop_zone)

        # Probe Loading Status
        self.probe_status_lbl = QLabel("")
        self.probe_status_lbl.setObjectName("mutedText")
        self.probe_status_lbl.setVisible(False)
        layout.addWidget(self.probe_status_lbl)

        # Video Preview & Config Card
        self.config_card = make_glass_card()
        cfg_lay = QVBoxLayout(self.config_card)
        cfg_lay.setContentsMargins(20, 18, 20, 20)
        cfg_lay.setSpacing(14)

        # Selected Video Summary Row
        top_row = QHBoxLayout()
        top_row.setSpacing(14)
        self.thumb_lbl = QLabel("No Video")
        self.thumb_lbl.setAlignment(Qt.AlignmentFlag.AlignCenter)
        self.thumb_lbl.setFixedSize(124, 72)
        self.thumb_lbl.setStyleSheet(
            "background: rgba(255,255,255,0.06); border: 1px solid rgba(255,255,255,0.16); border-radius: 12px;"
        )
        top_row.addWidget(self.thumb_lbl)

        meta_col = QVBoxLayout()
        meta_col.setSpacing(4)
        self.video_name_lbl = QLabel("Select a video to configure 2x / 4x AI upscaling")
        self.video_name_lbl.setStyleSheet("font-size: 15px; font-weight: 700; color: #FFFFFF;")
        self.video_meta_lbl = QLabel("Original metadata & live target resolution will appear here.")
        self.video_meta_lbl.setObjectName("mutedText")
        self.video_meta_lbl.setWordWrap(True)
        self.res_preview_lbl = QLabel("Original —  →  Target —")
        self.res_preview_lbl.setObjectName("resHighlight")
        meta_col.addWidget(self.video_name_lbl)
        meta_col.addWidget(self.video_meta_lbl)
        meta_col.addWidget(self.res_preview_lbl)
        top_row.addLayout(meta_col, 1)

        self.clear_video_btn = QPushButton("Clear")
        self.clear_video_btn.setObjectName("glassBtn")
        self.clear_video_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.clear_video_btn.setVisible(False)
        self.clear_video_btn.clicked.connect(self._clear_selected_video)
        top_row.addWidget(self.clear_video_btn)
        cfg_lay.addLayout(top_row)

        # Controls Grid
        grid = QGridLayout()
        grid.setHorizontalSpacing(18)
        grid.setVerticalSpacing(12)

        lbl_engine = QLabel("UPSCALE ENGINE")
        lbl_engine.setObjectName("sectionLabel")
        self.engine_pills = PillGroup(
            [
                (ENGINE_ESRGAN, "Real-ESRGAN AI (Vulkan GPU)"),
                (ENGINE_FFMPEG, "FFmpeg Fast-AI (Lanczos + CAS)"),
            ],
            ENGINE_ESRGAN,
        )
        self.engine_pills.changed.connect(self._on_engine_changed)

        lbl_model = QLabel("REAL-ESRGAN MODEL")
        lbl_model.setObjectName("sectionLabel")
        self.model_combo = QComboBox()
        for key, label, _ in MODELS:
            self.model_combo.addItem(label, key)

        lbl_scale = QLabel("SCALE (TRUE 2x / 4x)")
        lbl_scale.setObjectName("sectionLabel")
        self.scale_pills = PillGroup([("2", "2x"), ("4", "4x")], "2")
        self.scale_pills.changed.connect(lambda _: self._update_target_res_label())

        lbl_codec = QLabel("OUTPUT CODEC")
        lbl_codec.setObjectName("sectionLabel")
        self.codec_pills = PillGroup(CODECS, "h265")

        lbl_quality = QLabel("QUALITY")
        lbl_quality.setObjectName("sectionLabel")
        self.quality_pills = PillGroup(QUALITIES, "ultra")

        lbl_profile = QLabel("CONTENT PROFILE")
        lbl_profile.setObjectName("sectionLabel")
        self.profile_pills = PillGroup(PROFILES, "live_action")

        grid.addWidget(lbl_engine, 0, 0, 1, 2)
        grid.addWidget(self.engine_pills, 1, 0, 1, 2)

        grid.addWidget(lbl_model, 2, 0)
        grid.addWidget(lbl_scale, 2, 1)
        grid.addWidget(self.model_combo, 3, 0)
        grid.addWidget(self.scale_pills, 3, 1)

        grid.addWidget(lbl_codec, 4, 0)
        grid.addWidget(lbl_quality, 4, 1)
        grid.addWidget(self.codec_pills, 5, 0)
        grid.addWidget(self.quality_pills, 5, 1)

        grid.addWidget(lbl_profile, 6, 0, 1, 2)
        grid.addWidget(self.profile_pills, 7, 0, 1, 2)
        cfg_lay.addLayout(grid)

        # CTA Row
        cta_row = QHBoxLayout()
        cta_row.setSpacing(10)
        self.add_queue_btn = QPushButton("Add to Upscale Queue  →")
        self.add_queue_btn.setObjectName("primaryPillBtn")
        self.add_queue_btn.setMinimumHeight(46)
        self.add_queue_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.add_queue_btn.setEnabled(False)
        self.add_queue_btn.clicked.connect(lambda: self._enqueue_selected_video(auto_start=True))
        cta_row.addWidget(self.add_queue_btn, 1)

        self.open_out_quick_btn = QPushButton("Output Folder")
        self.open_out_quick_btn.setObjectName("glassBtn")
        self.open_out_quick_btn.setMinimumHeight(46)
        self.open_out_quick_btn.setCursor(Qt.CursorShape.PointingHandCursor)
        self.open_out_quick_btn.clicked.connect(lambda: open_path_in_os(self.output_dir))
        cta_row.addWidget(self.open_out_quick_btn)
        cfg_lay.addLayout(cta_row)

        layout.addWidget(self.config_card)
        layout.addStretch(1)
        return self._wrap_scroll(content)

    # -- Queue Page ---------------------------------------------------------

    def _build_queue_page(self) -> QWidget:
        content = QWidget()
        layout = QVBoxLayout(content)
        layout.setContentsMargins(24, 24, 24, 28)
        layout.setSpacing(14)

        hdr = QHBoxLayout()
        col = QVBoxLayout()
        t = QLabel("Queue")
        t.setObjectName("pageTitle")
        self.queue_sub_lbl = QLabel("No active or pending jobs")
        self.queue_sub_lbl.setObjectName("mutedText")
        col.addWidget(t)
        col.addWidget(self.queue_sub_lbl)
        hdr.addLayout(col, 1)

        self.open_folder_queue_btn = QPushButton("Open Output Folder")
        self.open_folder_queue_btn.setObjectName("glassBtn")
        self.open_folder_queue_btn.clicked.connect(lambda: open_path_in_os(self.output_dir))
        hdr.addWidget(self.open_folder_queue_btn)
        layout.addLayout(hdr)

        self.queue_list_layout = QVBoxLayout()
        self.queue_list_layout.setSpacing(12)
        layout.addLayout(self.queue_list_layout)
        layout.addStretch(1)
        return self._wrap_scroll(content)

    # -- History Page -------------------------------------------------------

    def _build_history_page(self) -> QWidget:
        content = QWidget()
        layout = QVBoxLayout(content)
        layout.setContentsMargins(24, 24, 24, 28)
        layout.setSpacing(14)

        hdr = QHBoxLayout()
        col = QVBoxLayout()
        t = QLabel("History")
        t.setObjectName("pageTitle")
        self.history_sub_lbl = QLabel("Completed upscaled videos")
        self.history_sub_lbl.setObjectName("mutedText")
        col.addWidget(t)
        col.addWidget(self.history_sub_lbl)
        hdr.addLayout(col, 1)

        btn_open = QPushButton("Open Videos/UpscaleXPro")
        btn_open.setObjectName("glassBtn")
        btn_open.clicked.connect(lambda: open_path_in_os(self.output_dir))
        hdr.addWidget(btn_open)
        layout.addLayout(hdr)

        self.history_list_layout = QVBoxLayout()
        self.history_list_layout.setSpacing(10)
        layout.addLayout(self.history_list_layout)
        layout.addStretch(1)
        return self._wrap_scroll(content)

    # -- Settings Page ------------------------------------------------------

    def _build_settings_page(self) -> QWidget:
        content = QWidget()
        layout = QVBoxLayout(content)
        layout.setContentsMargins(24, 24, 24, 28)
        layout.setSpacing(16)

        t = QLabel("Settings")
        t.setObjectName("pageTitle")
        sub = QLabel("Appearance, Real-ESRGAN Vulkan engine, output directory, and updates")
        sub.setObjectName("mutedText")
        layout.addWidget(t)
        layout.addWidget(sub)

        # Appearance Card
        app_card = make_glass_card()
        al = QVBoxLayout(app_card)
        al.setContentsMargins(18, 16, 18, 18)
        al.setSpacing(10)
        l1 = QLabel("APPEARANCE (2 DARK THEMES)")
        l1.setObjectName("sectionLabel")
        al.addWidget(l1)
        self.theme_pills = PillGroup(
            [
                (THEME_AURORA, "Aurora Glass (Default)"),
                (THEME_AMOLED, "AMOLED Ghost (#000000)"),
            ],
            self.theme_mode,
        )
        self.theme_pills.changed.connect(self._set_theme)
        al.addWidget(self.theme_pills)
        layout.addWidget(app_card)

        # Real-ESRGAN Engine Card
        esr_card = make_glass_card()
        el = QVBoxLayout(esr_card)
        el.setContentsMargins(18, 16, 18, 18)
        el.setSpacing(10)
        l2 = QLabel("REAL-ESRGAN NCNN VULKAN ENGINE")
        l2.setObjectName("sectionLabel")
        self.esrgan_status_lbl = QLabel("Checking cache...")
        self.esrgan_status_lbl.setObjectName("mutedText")
        self.esrgan_dl_bar = QProgressBar()
        self.esrgan_dl_bar.setRange(0, 100)
        self.esrgan_dl_bar.setValue(0)
        self.esrgan_dl_bar.setVisible(False)
        btn_row = QHBoxLayout()
        self.esrgan_dl_btn = QPushButton("Download / Cache Vulkan Engine")
        self.esrgan_dl_btn.setObjectName("primaryPillBtn")
        self.esrgan_dl_btn.clicked.connect(self._start_esrgan_download)
        btn_clear_esr = QPushButton("Clear Cache")
        btn_clear_esr.setObjectName("glassBtn")
        btn_clear_esr.clicked.connect(self._clear_esrgan_cache)
        btn_row.addWidget(self.esrgan_dl_btn)
        btn_row.addWidget(btn_clear_esr)
        btn_row.addStretch(1)
        el.addWidget(l2)
        el.addWidget(self.esrgan_status_lbl)
        el.addWidget(self.esrgan_dl_bar)
        el.addLayout(btn_row)
        layout.addWidget(esr_card)

        # Output Folder & Tray Behavior
        out_card = make_glass_card()
        ol = QVBoxLayout(out_card)
        ol.setContentsMargins(18, 16, 18, 18)
        ol.setSpacing(10)
        l3 = QLabel("OUTPUT & BACKGROUND BEHAVIOR")
        l3.setObjectName("sectionLabel")
        path_row = QHBoxLayout()
        self.out_path_edit = QLineEdit(str(self.output_dir))
        self.out_path_edit.setReadOnly(True)
        btn_choose_out = QPushButton("Change Folder")
        btn_choose_out.setObjectName("glassBtn")
        btn_choose_out.clicked.connect(self._choose_output_dir)
        path_row.addWidget(self.out_path_edit, 1)
        path_row.addWidget(btn_choose_out)
        self.chk_tray = QCheckBox("Minimize to System Tray if closed while upscaling")
        self.chk_tray.setChecked(self.minimize_to_tray)
        self.chk_tray.toggled.connect(self._on_tray_toggled)
        self.chk_notify = QCheckBox("Show Windows Tray notifications on completion / failure")
        self.chk_notify.setChecked(self.notifications_enabled)
        self.chk_notify.toggled.connect(self._on_notify_toggled)
        ol.addWidget(l3)
        ol.addLayout(path_row)
        ol.addWidget(self.chk_tray)
        ol.addWidget(self.chk_notify)
        layout.addWidget(out_card)

        # Eclipse Core & Updates
        ec_card = make_glass_card()
        ecl = QVBoxLayout(ec_card)
        ecl.setContentsMargins(18, 16, 18, 18)
        ecl.setSpacing(10)
        l4 = QLabel("ECLIPSE CORE & SELF-UPDATER")
        l4.setObjectName("sectionLabel")
        self.eclipse_status_lbl = QLabel(f"App ID: {ECLIPSE_APP_ID} • Ready to sync")
        self.eclipse_status_lbl.setObjectName("mutedText")
        ec_btns = QHBoxLayout()
        btn_sync = QPushButton("Refresh Eclipse Core")
        btn_sync.setObjectName("glassBtn")
        btn_sync.clicked.connect(self._sync_eclipse_core)
        self.btn_check_upd = QPushButton("Check for Updates")
        self.btn_check_upd.setObjectName("primaryPillBtn")
        self.btn_check_upd.clicked.connect(self._check_for_updates)
        ec_btns.addWidget(btn_sync)
        ec_btns.addWidget(self.btn_check_upd)
        ec_btns.addStretch(1)
        ecl.addWidget(l4)
        ecl.addWidget(self.eclipse_status_lbl)
        ecl.addLayout(ec_btns)
        layout.addWidget(ec_card)

        # Compact About card inside Settings
        about_card = make_glass_card()
        abl = QHBoxLayout(about_card)
        abl.setContentsMargins(18, 16, 18, 16)
        abl.setSpacing(14)
        ab_icon = QLabel()
        ab_icon.setPixmap(self.app_icon.pixmap(48, 48))
        abl.addWidget(ab_icon)
        ab_col = QVBoxLayout()
        ab_col.setSpacing(2)
        ab_name = QLabel(f"{APP_NAME}  v{APP_VERSION} (Build {APP_BUILD})")
        ab_name.setStyleSheet("font-weight: 700; font-size: 14px; color: #FFFFFF;")
        ab_credit = QLabel(DEVELOPER_CREDIT)
        ab_credit.setObjectName("mutedText")
        ab_repo = QLabel(f"Repo: {REPO_SLUG}  •  Eclipse Core ID: {ECLIPSE_APP_ID}")
        ab_repo.setObjectName("mutedText")
        ab_col.addWidget(ab_name)
        ab_col.addWidget(ab_credit)
        ab_col.addWidget(ab_repo)
        abl.addLayout(ab_col, 1)
        layout.addWidget(about_card)

        layout.addStretch(1)
        return self._wrap_scroll(content)

    # -- About Page ---------------------------------------------------------

    def _build_about_page(self) -> QWidget:
        content = QWidget()
        layout = QVBoxLayout(content)
        layout.setContentsMargins(24, 24, 24, 28)
        layout.setSpacing(16)

        t = QLabel("About")
        t.setObjectName("pageTitle")
        layout.addWidget(t)

        card = make_glass_card()
        cl = QVBoxLayout(card)
        cl.setContentsMargins(24, 22, 24, 22)
        cl.setSpacing(12)

        top = QHBoxLayout()
        top.setSpacing(16)
        ic = QLabel()
        ic.setPixmap(self.app_icon.pixmap(64, 64))
        top.addWidget(ic)
        tcol = QVBoxLayout()
        tcol.setSpacing(4)
        n = QLabel(APP_NAME)
        n.setStyleSheet("font-size: 22px; font-weight: 700; color: #FFFFFF;")
        v = QLabel(f"Windows Desktop Companion • v{APP_VERSION} (Build {APP_BUILD})")
        v.setStyleSheet("font-size: 13px; color: #E2D9FF;")
        c = QLabel(DEVELOPER_CREDIT)
        c.setObjectName("mutedText")
        tcol.addWidget(n)
        tcol.addWidget(v)
        tcol.addWidget(c)
        top.addLayout(tcol, 1)
        cl.addLayout(top)

        desc = QLabel(
            "UpscaleX Pro Desktop brings GPU-accelerated Real-ESRGAN NCNN Vulkan (AMD / NVIDIA / Intel) "
            "and instant offline FFmpeg Fast-AI (Lanczos + CAS / unsharp + hqdn3d) video upscaling to Windows. "
            "Exports true 2x & 4x resolution with exact original FPS, BT.709 color tags, and verbatim audio passthrough."
        )
        desc.setWordWrap(True)
        desc.setObjectName("mutedText")
        cl.addWidget(desc)

        info = QLabel(
            f"Repository:  github.com/{REPO_SLUG}\n"
            f"Eclipse Core ID:  {ECLIPSE_APP_ID}\n"
            f"Default Output:  Videos/UpscaleXPro/"
        )
        info.setStyleSheet("color: #FFFFFF; font-size: 12px;")
        cl.addWidget(info)

        row = QHBoxLayout()
        btn_rel = QPushButton("Open GitHub Releases")
        btn_rel.setObjectName("primaryPillBtn")
        btn_rel.clicked.connect(lambda: webbrowser.open(RELEASES_PAGE_URL))
        btn_upd = QPushButton("Check for Updates")
        btn_upd.setObjectName("glassBtn")
        btn_upd.clicked.connect(self._check_for_updates)
        row.addWidget(btn_rel)
        row.addWidget(btn_upd)
        row.addStretch(1)
        cl.addLayout(row)

        layout.addWidget(card)
        layout.addStretch(1)
        return self._wrap_scroll(content)

    # -- Video Selection & Config Logic -------------------------------------

    def _browse_video(self) -> None:
        path, _ = QFileDialog.getOpenFileName(
            self,
            "Select Video to Upscale",
            str(Path.home() / "Videos"),
            "Video Files (*.mp4 *.mkv *.mov *.webm)",
        )
        if path:
            self._load_video_path(path)

    def _load_video_path(self, path: str) -> None:
        if Path(path).suffix.lower() not in SUPPORTED_VIDEO_EXTS:
            QMessageBox.warning(
                self,
                "Unsupported File",
                "UpscaleX Pro accepts video files only (MP4, MKV, MOV, WEBM).",
            )
            return
        self.probe_status_lbl.setText(f"Analyzing video metadata: {Path(path).name}...")
        self.probe_status_lbl.setVisible(True)
        self.add_queue_btn.setEnabled(False)
        worker = ProbeWorker(path, self)
        worker.finished_probe.connect(self._on_video_probed)
        worker.failed_probe.connect(self._on_video_probe_failed)
        self._probe_worker = worker
        worker.start()

    def _on_video_probed(self, info: VideoInfo) -> None:
        self.probe_status_lbl.setVisible(False)
        self.selected_video = info
        self.video_name_lbl.setText(info.file_name)
        audio_text = f"Audio: {info.audio_codec}" if info.has_audio else "No audio"
        self.video_meta_lbl.setText(
            f"{format_duration(info.duration_s)}  •  {format_size(info.file_size)}  •  "
            f"{info.fps:.2f} fps  •  {audio_text}"
        )
        if info.thumb_png:
            pm = QPixmap()
            if pm.loadFromData(QByteArray(info.thumb_png)):
                scaled = pm.scaled(
                    self.thumb_lbl.size(),
                    Qt.AspectRatioMode.KeepAspectRatioByExpanding,
                    Qt.TransformationMode.SmoothTransformation,
                )
                self.thumb_lbl.setPixmap(scaled)
        else:
            self.thumb_lbl.clear()
            self.thumb_lbl.setText("Video Ready")

        # Live video ambient color tint!
        self.ambient_canvas.set_ambient_colors(info.ambient_primary, info.ambient_secondary, True)
        self.hero_banner.set_ambient(info.ambient_primary, info.ambient_secondary)
        self._apply_theme(info.ambient_secondary)

        self.clear_video_btn.setVisible(True)
        self.add_queue_btn.setEnabled(not self.eclipse_config.maintenance_mode)
        self._update_target_res_label()

    def _on_video_probe_failed(self, msg: str) -> None:
        self.probe_status_lbl.setVisible(False)
        QMessageBox.critical(self, "Could Not Read Video", msg)

    def _clear_selected_video(self) -> None:
        self.selected_video = None
        self.thumb_lbl.clear()
        self.thumb_lbl.setText("No Video")
        self.video_name_lbl.setText("Select a video to configure 2x / 4x AI upscaling")
        self.video_meta_lbl.setText("Original metadata & live target resolution will appear here.")
        self.res_preview_lbl.setText("Original —  →  Target —")
        self.clear_video_btn.setVisible(False)
        self.add_queue_btn.setEnabled(False)
        self.ambient_canvas.set_ambient_colors("#5A3FA3", "#C98CA7", False)
        self._apply_theme(None)

    def _on_engine_changed(self, engine: str) -> None:
        self.model_combo.setEnabled(engine == ENGINE_ESRGAN)

    def _update_target_res_label(self) -> None:
        if not self.selected_video:
            self.res_preview_lbl.setText("Original —  →  Target —")
            return
        scale = int(self.scale_pills.value())
        tw, th = self.selected_video.target_resolution(scale)
        tier = resolution_tier(tw, th)
        self.res_preview_lbl.setText(
            f"Original {self.selected_video.eff_width}×{self.selected_video.eff_height}  →  "
            f"Target ({scale}x) {tw}×{th}  ({tier})"
        )

    # -- Queue Management ---------------------------------------------------

    def _enqueue_selected_video(self, auto_start: bool = True) -> None:
        if not self.selected_video:
            return
        if self.eclipse_config.maintenance_mode:
            QMessageBox.information(
                self,
                "Maintenance Mode",
                self.eclipse_config.maintenance_message or "Upscaling is temporarily paused via Eclipse Core.",
            )
            return
        info = self.selected_video
        scale = int(self.scale_pills.value())
        tw, th = info.target_resolution(scale)
        est_frames = max(0, int(round(info.duration_s * info.fps)))
        job = UpscaleJob(
            job_id=uuid.uuid4().hex,
            source_path=info.path,
            file_name=info.file_name,
            source_w=info.eff_width,
            source_h=info.eff_height,
            target_w=tw,
            target_h=th,
            fps=info.fps,
            duration_s=info.duration_s,
            has_audio=info.has_audio,
            audio_codec=info.audio_codec,
            engine=self.engine_pills.value(),
            model=str(self.model_combo.currentData()),
            scale=scale,
            codec=self.codec_pills.value(),
            quality=self.quality_pills.value(),
            profile=self.profile_pills.value(),
            output_dir=str(self.output_dir),
            ambient_primary=info.ambient_primary,
            ambient_secondary=info.ambient_secondary,
            total_frames=est_frames,
        )
        self.jobs.insert(0, job)
        self._switch_page("queue")
        self._refresh_queue_ui()
        if auto_start and not (self._active_worker and self._active_worker.isRunning()):
            self._start_job(job.job_id)

    def _find_job(self, job_id: str) -> Optional[UpscaleJob]:
        for j in self.jobs:
            if j.job_id == job_id:
                return j
        return None

    def _start_job(self, job_id: str) -> None:
        if self._active_worker is not None and self._active_worker.isRunning():
            return
        job = self._find_job(job_id)
        if not job:
            return
        job.status = "Processing"
        job.progress = 0.0
        job.stage = "Initializing pipeline..."
        job.error_message = ""

        # Tint studio ambiance with the actively upscaling video's dominant colors
        self.ambient_canvas.set_ambient_colors(job.ambient_primary, job.ambient_secondary, True)
        self._apply_theme(job.ambient_secondary)

        worker = UpscaleWorker(job, self)
        worker.progress.connect(self._on_job_progress)
        worker.completed.connect(self._on_job_completed)
        worker.failed.connect(self._on_job_failed)
        self._active_worker = worker
        self._refresh_queue_ui()
        worker.start()

    def _cancel_or_remove_job(self, job_id: str) -> None:
        job = self._find_job(job_id)
        if not job:
            return
        if job.status == "Processing" and self._active_worker and self._active_worker.isRunning():
            self._active_worker.cancel()
        else:
            self.jobs = [j for j in self.jobs if j.job_id != job_id]
            self._refresh_queue_ui()

    def _on_job_progress(
        self,
        job_id: str,
        frac: float,
        stage: str,
        done: int,
        total: int,
        fps: float,
        eta: float,
    ) -> None:
        job = self._find_job(job_id)
        if not job:
            return
        job.progress = frac
        job.stage = stage
        job.processed_frames = done
        if total > 0:
            job.total_frames = total
        job.current_fps = fps
        job.eta_s = eta
        self._refresh_queue_ui()

    def _on_job_completed(self, job_id: str, output_path: str, size_bytes: int) -> None:
        job = self._find_job(job_id)
        self._active_worker = None
        if job:
            engine_lbl = f"Real-ESRGAN ({job.model})" if job.engine == ENGINE_ESRGAN else "FFmpeg Fast-AI"
            codec_lbl = "H.265 HEVC" if job.codec == "h265" else "H.264 AVC"
            entry = HistoryEntry(
                entry_id=uuid.uuid4().hex,
                file_name=Path(output_path).name,
                output_path=output_path,
                input_res=f"{job.source_w}×{job.source_h}",
                output_res=f"{job.target_w}×{job.target_h}",
                scale=job.scale,
                engine_label=engine_lbl,
                codec_label=codec_lbl,
                file_size=size_bytes,
                completed_at=time.time(),
            )
            self.history.insert(0, entry)
            self._save_history()
            self.jobs = [j for j in self.jobs if j.job_id != job_id]
            self._notify(
                "Upscale Complete",
                f"{Path(output_path).name} ({job.target_w}×{job.target_h}) saved. Click to open folder.",
                Path(output_path).parent,
            )
        self._refresh_queue_ui()
        self._refresh_history_ui()
        self._start_next_queued_if_any()

    def _on_job_failed(self, job_id: str, message: str, was_cancelled: bool) -> None:
        job = self._find_job(job_id)
        self._active_worker = None
        if job:
            job.status = "Cancelled" if was_cancelled else "Failed"
            job.error_message = message
            job.stage = message
            if not was_cancelled:
                self._notify("Upscale Failed", f"{job.file_name}: {message[:120]}", self.output_dir)
        self._refresh_queue_ui()

    def _start_next_queued_if_any(self) -> None:
        if self._active_worker and self._active_worker.isRunning():
            return
        for j in reversed(self.jobs):
            if j.status == "Queued":
                self._start_job(j.job_id)
                return

    def _clear_layout(self, layout: QVBoxLayout) -> None:
        while layout.count():
            item = layout.takeAt(0)
            w = item.widget()
            if w is not None:
                w.deleteLater()

    def _refresh_queue_ui(self) -> None:
        self._clear_layout(self.queue_list_layout)
        self._update_queue_nav_label()
        self.queue_sub_lbl.setText(
            "No active or pending jobs"
            if not self.jobs
            else f"{len(self.jobs)} {'job' if len(self.jobs) == 1 else 'jobs'} in queue"
        )
        if not self.jobs:
            empty = make_glass_card()
            el = QVBoxLayout(empty)
            el.setContentsMargins(28, 32, 28, 32)
            el.setSpacing(8)
            t = QLabel("Queue Is Empty")
            t.setAlignment(Qt.AlignmentFlag.AlignCenter)
            t.setStyleSheet("font-size: 16px; font-weight: 700; color: #FFFFFF;")
            s = QLabel("Pick a video from Home to queue Real-ESRGAN Vulkan GPU or FFmpeg Fast-AI upscaling.")
            s.setAlignment(Qt.AlignmentFlag.AlignCenter)
            s.setObjectName("mutedText")
            s.setWordWrap(True)
            go = QPushButton("Go to Home")
            go.setObjectName("primaryPillBtn")
            go.clicked.connect(lambda: self._switch_page("home"))
            el.addWidget(t)
            el.addWidget(s)
            el.addSpacing(6)
            el.addWidget(go, alignment=Qt.AlignmentFlag.AlignCenter)
            self.queue_list_layout.addWidget(empty)
            return

        has_active = any(j.status == "Processing" for j in self.jobs)
        for job in self.jobs:
            is_proc = job.status == "Processing"
            card = make_glass_card("activeJobCard" if is_proc else "glassCard")
            cl = QVBoxLayout(card)
            cl.setContentsMargins(18, 16, 18, 16)
            cl.setSpacing(10)

            top = QHBoxLayout()
            tcol = QVBoxLayout()
            tcol.setSpacing(2)
            name = QLabel(job.file_name)
            name.setStyleSheet("font-size: 15px; font-weight: 700; color: #FFFFFF;")
            eng = f"Real-ESRGAN • {job.model}" if job.engine == ENGINE_ESRGAN else "FFmpeg Fast-AI"
            codec_lbl = "H.265" if job.codec == "h265" else "H.264"
            meta = QLabel(
                f"{eng}  •  {job.scale}x ({job.source_w}×{job.source_h} → {job.target_w}×{job.target_h})  •  {codec_lbl}"
            )
            meta.setObjectName("mutedText")
            tcol.addWidget(name)
            tcol.addWidget(meta)
            top.addLayout(tcol, 1)

            badge = QLabel(f"{job.status} {int(job.progress * 100)}%" if is_proc else job.status)
            badge.setStyleSheet(
                "background: #FFFFFF; color: #1A1132; border-radius: 11px; padding: 4px 10px; font-weight: 700; font-size: 11px;"
                if is_proc
                else "background: rgba(255,255,255,0.12); color: #FFFFFF; border-radius: 11px; padding: 4px 10px; font-weight: 600; font-size: 11px;"
            )
            top.addWidget(badge)
            cl.addLayout(top)

            bar = QProgressBar()
            bar.setRange(0, 1000)
            bar.setValue(int(max(0.0, min(1.0, job.progress)) * 1000))
            bar.setTextVisible(False)
            cl.addWidget(bar)

            stats_parts = [job.stage]
            if job.total_frames > 0:
                stats_parts.append(f"{job.processed_frames}/{job.total_frames} frames")
            if job.current_fps > 0.05:
                stats_parts.append(f"{job.current_fps:.2f} fps")
            if job.eta_s > 0.5 and is_proc:
                stats_parts.append(f"ETA {format_duration(job.eta_s)}")
            stats_lbl = QLabel("  •  ".join(stats_parts))
            stats_lbl.setObjectName("mutedText")
            stats_lbl.setWordWrap(True)
            cl.addWidget(stats_lbl)

            btn_row = QHBoxLayout()
            btn_row.addStretch(1)
            if is_proc:
                cancel_btn = QPushButton("Cancel Upscale")
                cancel_btn.setObjectName("dangerPill")
                cancel_btn.clicked.connect(lambda _=False, jid=job.job_id: self._cancel_or_remove_job(jid))
                btn_row.addWidget(cancel_btn)
            else:
                if not has_active:
                    label = "Retry Upscale" if job.status in ("Failed", "Cancelled") else "Start Upscale"
                    start_btn = QPushButton(label)
                    start_btn.setObjectName("primaryPillBtn")
                    start_btn.clicked.connect(lambda _=False, jid=job.job_id: self._start_job(jid))
                    btn_row.addWidget(start_btn)
                rm_btn = QPushButton("Remove")
                rm_btn.setObjectName("glassBtn")
                rm_btn.clicked.connect(lambda _=False, jid=job.job_id: self._cancel_or_remove_job(jid))
                btn_row.addWidget(rm_btn)
            cl.addLayout(btn_row)
            self.queue_list_layout.addWidget(card)

    def _refresh_history_ui(self) -> None:
        self._clear_layout(self.history_list_layout)
        self.history_sub_lbl.setText(
            f"{len(self.history)} completed {'video' if len(self.history) == 1 else 'videos'}"
        )
        if not self.history:
            empty = make_glass_card()
            el = QVBoxLayout(empty)
            el.setContentsMargins(28, 32, 28, 32)
            t = QLabel("No Completed Exports Yet")
            t.setAlignment(Qt.AlignmentFlag.AlignCenter)
            t.setStyleSheet("font-size: 16px; font-weight: 700; color: #FFFFFF;")
            s = QLabel("Finished 2x and 4x upscaled videos will appear here with Play and Open Folder actions.")
            s.setAlignment(Qt.AlignmentFlag.AlignCenter)
            s.setObjectName("mutedText")
            el.addWidget(t)
            el.addWidget(s)
            self.history_list_layout.addWidget(empty)
            return

        for entry in self.history:
            card = make_glass_card()
            cl = QHBoxLayout(card)
            cl.setContentsMargins(18, 14, 18, 14)
            cl.setSpacing(12)

            info_col = QVBoxLayout()
            info_col.setSpacing(2)
            name = QLabel(entry.file_name)
            name.setStyleSheet("font-size: 14px; font-weight: 700; color: #FFFFFF;")
            meta = QLabel(
                f"{entry.input_res} → {entry.output_res}  •  {entry.engine_label}  •  "
                f"{entry.codec_label}  •  {format_size(entry.file_size)}"
            )
            meta.setObjectName("mutedText")
            info_col.addWidget(name)
            info_col.addWidget(meta)
            cl.addLayout(info_col, 1)

            btn_play = QPushButton("Play")
            btn_play.setObjectName("primaryPillBtn")
            btn_play.clicked.connect(lambda _=False, p=entry.output_path: open_path_in_os(Path(p)))
            btn_dir = QPushButton("Folder")
            btn_dir.setObjectName("glassBtn")
            btn_dir.clicked.connect(lambda _=False, p=entry.output_path: open_path_in_os(Path(p).parent))
            btn_del = QPushButton("Remove")
            btn_del.setObjectName("dangerPill")
            btn_del.clicked.connect(lambda _=False, eid=entry.entry_id: self._delete_history_entry(eid))
            cl.addWidget(btn_play)
            cl.addWidget(btn_dir)
            cl.addWidget(btn_del)
            self.history_list_layout.addWidget(card)

    def _delete_history_entry(self, entry_id: str) -> None:
        self.history = [h for h in self.history if h.entry_id != entry_id]
        self._save_history()
        self._refresh_history_ui()

    # -- Settings Actions ---------------------------------------------------

    def _choose_output_dir(self) -> None:
        picked = QFileDialog.getExistingDirectory(self, "Choose Output Folder", str(self.output_dir))
        if picked:
            self.output_dir = Path(picked)
            self.output_dir.mkdir(parents=True, exist_ok=True)
            self.out_path_edit.setText(str(self.output_dir))
            self._save_settings()

    def _on_tray_toggled(self, checked: bool) -> None:
        self.minimize_to_tray = checked
        self._save_settings()

    def _on_notify_toggled(self, checked: bool) -> None:
        self.notifications_enabled = checked
        self._save_settings()

    def _refresh_esrgan_status(self) -> None:
        if is_esrgan_cached():
            exe = find_esrgan_exe()
            self.esrgan_status_lbl.setText(f"Cached & Ready: {exe}")
            self.esrgan_dl_btn.setText("Verified (Re-check)")
        else:
            self.esrgan_status_lbl.setText(
                f"Not cached yet — will auto-download on first Real-ESRGAN upscale into {ESRGAN_DIR}"
            )
            self.esrgan_dl_btn.setText("Download / Cache Vulkan Engine")

    def _start_esrgan_download(self) -> None:
        if self._esrgan_dl_worker and self._esrgan_dl_worker.isRunning():
            return
        self.esrgan_dl_bar.setVisible(True)
        self.esrgan_dl_bar.setValue(0)
        self.esrgan_dl_btn.setEnabled(False)
        worker = EsrganDownloadWorker(self)
        worker.progress.connect(self._on_esrgan_dl_progress)
        worker.completed.connect(self._on_esrgan_dl_done)
        worker.failed.connect(self._on_esrgan_dl_failed)
        self._esrgan_dl_worker = worker
        worker.start()

    def _on_esrgan_dl_progress(self, pct: int, msg: str) -> None:
        self.esrgan_dl_bar.setValue(pct)
        self.esrgan_status_lbl.setText(msg)

    def _on_esrgan_dl_done(self, exe_path: str) -> None:
        self.esrgan_dl_bar.setVisible(False)
        self.esrgan_dl_btn.setEnabled(True)
        self._refresh_esrgan_status()
        QMessageBox.information(self, "Real-ESRGAN Ready", f"Vulkan GPU engine cached at:\n{exe_path}")

    def _on_esrgan_dl_failed(self, msg: str) -> None:
        self.esrgan_dl_bar.setVisible(False)
        self.esrgan_dl_btn.setEnabled(True)
        self._refresh_esrgan_status()
        QMessageBox.warning(self, "Engine Download Failed", msg)

    def _clear_esrgan_cache(self) -> None:
        if ESRGAN_DIR.exists():
            shutil.rmtree(ESRGAN_DIR, ignore_errors=True)
        self._refresh_esrgan_status()

    # -- Eclipse Core & Updater ---------------------------------------------

    def _sync_eclipse_core(self) -> None:
        if self._eclipse_worker and self._eclipse_worker.isRunning():
            return
        self.eclipse_rail_lbl.setText("Eclipse Core: Syncing...")
        worker = EclipseSyncWorker(self)
        worker.synced.connect(self._on_eclipse_synced)
        self._eclipse_worker = worker
        worker.start()

    def _on_eclipse_synced(self, cfg: EclipseConfig) -> None:
        self.eclipse_config = cfg
        status_text = {
            "github-api": "Synced",
            "github-raw": "Synced (Raw)",
            "cache": "Cached",
            "offline": "Offline",
        }.get(cfg.source, cfg.source)
        self.eclipse_rail_lbl.setText(f"Eclipse Core: {status_text}")
        self.eclipse_status_lbl.setText(
            f"App ID: {ECLIPSE_APP_ID}  •  Status: {status_text}"
            + ("  •  Maintenance Mode ON" if cfg.maintenance_mode else "")
        )

        # Remote banner support
        show_banner = cfg.banner_enabled and (cfg.banner_title or cfg.banner_message)
        self.banner_card.setVisible(bool(show_banner))
        if show_banner:
            self.banner_title_lbl.setText(cfg.banner_title or APP_NAME)
            self.banner_msg_lbl.setText(cfg.banner_message)
            self.banner_link_btn.setVisible(cfg.banner_url.startswith("https://"))

        # Feature flags gate engines cleanly when provided
        esrgan_allowed = cfg.feature_flags.get("realesrgan_video_ai", True)
        fast_allowed = cfg.feature_flags.get("gpu_fast_upscale", True)
        if not esrgan_allowed and self.engine_pills.value() == ENGINE_ESRGAN and fast_allowed:
            self.engine_pills.set_value(ENGINE_FFMPEG, emit=True)

        if self.selected_video:
            self.add_queue_btn.setEnabled(not cfg.maintenance_mode)

        if cfg.maintenance_mode:
            QMessageBox.information(
                self,
                "Maintenance Mode",
                cfg.maintenance_message or "UpscaleX Pro is currently under maintenance via Eclipse Core.",
            )

    def _open_banner_url(self) -> None:
        url = self.eclipse_config.banner_url
        if url.startswith("https://"):
            webbrowser.open(url)

    def _check_for_updates(self) -> None:
        if self._update_worker and self._update_worker.isRunning():
            return
        self.btn_check_upd.setEnabled(False)
        self.btn_check_upd.setText("Checking...")
        worker = UpdateCheckWorker(self)
        worker.result.connect(self._on_update_result)
        self._update_worker = worker
        worker.start()

    def _on_update_result(self, res: dict) -> None:
        self.btn_check_upd.setEnabled(True)
        self.btn_check_upd.setText("Check for Updates")
        if not res.get("ok"):
            QMessageBox.warning(self, "Update Check Failed", f"Could not check releases:\n{res.get('error')}")
            return
        latest = res.get("latest_version", APP_VERSION)
        if res.get("has_update"):
            reply = QMessageBox.question(
                self,
                "Update Available",
                f"UpscaleX Pro v{latest} is available (current: v{APP_VERSION}).\n\nOpen download page?",
                QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
                QMessageBox.StandardButton.Yes,
            )
            if reply == QMessageBox.StandardButton.Yes:
                target = res.get("exe_url") or res.get("release_url") or RELEASES_PAGE_URL
                if target.startswith("https://"):
                    webbrowser.open(target)
        else:
            QMessageBox.information(
                self,
                "Up to Date",
                f"You are running the latest version (v{APP_VERSION}).",
            )


def main() -> int:
    app = QApplication(sys.argv)
    app.setApplicationName(APP_NAME)
    app.setOrganizationName("eclipse-lab-dev")
    app.setQuitOnLastWindowClosed(False)
    window = UpscaleXDesktopApp()
    window.show()
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
