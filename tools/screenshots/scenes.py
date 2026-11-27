import time
import tomllib
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

BOOK_FILE = "The Linux Command Line.pdf"
BOOK_TITLE = "The Linux Command Line"
FORM_SOURCE = "testing/fixtures/out/forms_all_field_types.pdf"
FORM_FILE = "/storage/emulated/0/Forms/form.pdf"
FORM_FIELD = (720, 592)
FORM_VALUE = "Ada Lovelace"

CHAPTER_PAGE = 117
CLEAN_PAGE = 137
COVER_PAGE = 1
TEXT_PAGE = 19
STORE_SLIDES = Path(__file__).with_name("store.toml")
HIGHLIGHTS = [
    ("Highlight pink-red", (270, 863), (1240, 913)),
    ("Highlight green", (270, 1343), (1240, 1421)),
    ("Highlight yellow", (270, 1425), (1240, 1552)),
]
CHAPTER_PART = "Part 1 – Learning the Shell"
CHAPTER_TITLE = "9 – Permissions"
SENTENCE_START = (270, 1425)
SENTENCE_END = (1240, 1552)
PARAGRAPH_START = (270, 1160)
PARAGRAPH_END = (1240, 1330)
NOTE_TEXT = "Why multi-user design still matters on a phone."
BOOKMARK_PAGES = [26, 68, 117, 205]
SEARCH_QUERY = "permissions"
MARGIN_PAGE = 137
SELECTION_START = (270, 925)
SELECTION_END = (1240, 1050)
DICTIONARY_WORD = (1055, 963)
DICTIONARY_SETTING = "Offline English dictionary"
SIGNATURE = [
    [(0.12, 0.70), (0.16, 0.42), (0.21, 0.24), (0.25, 0.40), (0.24, 0.66), (0.28, 0.44), (0.33, 0.28),
     (0.37, 0.46), (0.37, 0.70), (0.42, 0.50), (0.47, 0.44), (0.50, 0.58), (0.47, 0.70), (0.52, 0.56),
     (0.57, 0.36), (0.60, 0.20), (0.59, 0.52), (0.60, 0.72), (0.66, 0.56), (0.72, 0.50), (0.76, 0.62),
     (0.82, 0.54), (0.90, 0.46)],
    [(0.10, 0.84), (0.30, 0.80), (0.55, 0.82), (0.78, 0.78), (0.92, 0.80)],
]


@dataclass
class Step:
    name: str
    run: Callable
    prepare: bool


STEPS = []


def scene(name):
    def register(function):
        STEPS.append(Step(name, function, False))
        return function
    return register


def prepare(name):
    def register(function):
        STEPS.append(Step(name, function, True))
        return function
    return register


@prepare("first launch")
def first_launch(t):
    t.d.launch(settle=4)
    t.d.tap(id="skipButton", settle=2.5)
    t.d.find(id="versionChip")
    t.d.back(settle=2)
    t.d.tap(text="Scan for PDFs", settle=1.5)
    t.d.tap(text="Scan selected locations")
    t.d.tap(text="OK", settle=1.5)
    t.d.tap(text="Storage", settle=1.5)
    books = t.d.find(text="Books")
    box = t.d.find(id="locationCheckBox")
    t.d.tap(box.center[0], books.center[1])
    t.shot("scan-folders")
    t.d.tap(id="saveLocationsButton", settle=3)
    t.d.find(id="coverCard", timeout=60)
    time.sleep(6)


@prepare("reading progress")
def reading_progress(t):
    t.home("Library")
    covers = len(t.d.find_all(id="coverCard"))
    for index in range(min(covers, 5)):
        t.home("Library")
        cover = t.d.find(id="coverCard", index=index)
        t.d.tap(*cover.center, settle=2)
        pages = int(t.wait_reader().get("pageCount", "1"))
        t.goto(max(1, pages * (index + 2) // 9))
        time.sleep(1.5)


@prepare("highlights and notes")
def highlights_and_notes(t):
    t.reader(CHAPTER_PAGE)
    for colour, start, end in HIGHLIGHTS:
        t.select(start, end)
        t.d.tap(desc=colour, settle=1.2)
        t.clear_selection()
    t.select(PARAGRAPH_START, PARAGRAPH_END)
    t.d.tap(id="textSelectionNoteButton", settle=1.2)
    t.d.tap(id="noteEditor")
    t.d.type(NOTE_TEXT)
    t.d.tap(id="button1", settle=1.5)
    t.clear_selection()
    t.save_annotations()
    for page in BOOKMARK_PAGES:
        t.goto(page)
        t.menu("Bookmark Page")


@scene("store")
def store(t):
    scenes = {step.name: step.run for step in STEPS}
    slides = tomllib.loads(STORE_SLIDES.read_text())["slide"]
    t.prefix = "store/"
    try:
        for slide in slides:
            t.color_theme(slide.get("theme"))
            scenes[slide["shot"]](t)
    finally:
        t.prefix = ""
        t.color_theme()


@scene("home_library")
def home_library(t):
    t.home("Library")
    t.shot("home_library")


@scene("home_recent")
def home_recent(t):
    t.home("Recent")
    t.shot("home_recent")


@scene("home_folders")
def home_folders(t):
    t.home("Folders")
    t.shot("home_folders")


@scene("reader_light")
def reader_light(t):
    t.reader(COVER_PAGE)
    t.shot("reader_light")


@scene("reader_menu")
def reader_menu(t):
    t.reader(CLEAN_PAGE)
    t.open_menu(expanded=True)
    t.shot("reader_menu")


@scene("go_to_page_dialog")
def go_to_page_dialog(t):
    t.reader(CLEAN_PAGE)
    t.menu("Go To Page")
    t.shot("go_to_page_dialog")


@scene("go_to_page_page")
def go_to_page_page(t):
    t.reader(CLEAN_PAGE)
    t.menu("Go To Page")
    t.d.tap(id="button3", settle=3)
    t.shot("go_to_page_page")


@scene("table_of_contents")
def table_of_contents(t):
    t.reader(CLEAN_PAGE)
    t.menu("Table of Contents")
    part = t.d.find(text=CHAPTER_PART)
    toggle = t.d.find(id="toggleButton")
    t.d.tap(toggle.center[0], part.center[1], settle=1.5)
    t.shot("table_of_contents")


@scene("selection_highlight")
def selection_highlight(t):
    t.reader(CHAPTER_PAGE)
    t.select(SELECTION_START, SELECTION_END)
    t.shot("selection_highlight")


@scene("add_note")
def add_note(t):
    t.reader(CHAPTER_PAGE)
    t.select(SELECTION_START, SELECTION_END)
    t.d.tap(id="textSelectionNoteButton", settle=1.5)
    t.shot("add_note")
    t.d.tap(id="button2")
    t.clear_selection()


@scene("quote_share")
def quote_share(t):
    t.reader(CHAPTER_PAGE)
    t.select(SENTENCE_START, SENTENCE_END)
    t.d.tap(id="textSelectionShareButton", settle=2.5)
    t.shot("quote_share")
    t.d.tap(id="button2")


@scene("my_highlights")
def my_highlights(t):
    t.reader(CHAPTER_PAGE)
    t.menu("My Highlights")
    t.shot("my_highlights", settle=1.5)


@scene("my_notes")
def my_notes(t):
    t.reader(CHAPTER_PAGE)
    t.menu("My Notes")
    t.shot("my_notes", settle=1.5)


@scene("my_bookmarks")
def my_bookmarks(t):
    t.reader(CHAPTER_PAGE)
    t.menu("My Bookmarks")
    t.shot("my_bookmarks", settle=1.5)


@scene("navigation_history")
def navigation_history(t):
    t.reader(CLEAN_PAGE)
    for page in (205, 26, CLEAN_PAGE):
        t.goto(page)
    t.menu("Navigation History")
    t.d.tap(id="historyListButton", settle=1.5)
    t.shot("navigation_history")


@scene("search_snack_bar")
def search_snack_bar(t):
    t.reader(CHAPTER_PAGE)
    t.menu("Search")
    t.d.tap(id="editText")
    t.d.type(SEARCH_QUERY)
    t.d.tap(id="button1", settle=2)
    t.d.find(id="searchCounter", timeout=60)
    t.wait_reader()
    t.shot("search_snack_bar")


@scene("reader_dark")
def reader_dark(t):
    saved = t.d.preferences()
    t.night(True)
    try:
        t.reader(TEXT_PAGE)
        t.menu("Dark Mode")
        t.wait_reader()
        t.shot("reader_dark", settle=2)
        t.menu("Light Mode")
    except Exception:
        t.d.write_preferences(saved)
        raise
    finally:
        t.night(False)


@scene("reader_cropped")
def reader_cropped(t):
    t.reader(MARGIN_PAGE)
    t.shot("reader_uncropped")
    t.menu("Hide Margins")
    try:
        t.d.wait_gone(contains="Analyzing margins", timeout=180)
        t.wait_reader()
        t.shot("reader_cropped", settle=2)
    finally:
        t.menu("Show Margins")


@scene("dual_page")
def dual_page(t):
    t.settings("Reading", "Reading Mode", "Dual Page")
    try:
        t.reader(CLEAN_PAGE)
        t.shot("dual_page", settle=2)
    finally:
        t.settings("Reading", "Reading Mode", "Continuous")


@scene("text_mode")
def text_mode(t):
    t.reader(TEXT_PAGE)
    t.menu("Text Mode")
    t.reveal("readerControlsCard")
    t.shot("text_mode")
    t.reveal("backToPdfButton")
    t.d.tap(id="backToPdfButton", settle=1.5)


@scene("reader_fullscreen_buttons")
def reader_fullscreen_buttons(t):
    t.reader(CLEAN_PAGE)
    t.menu("Full Screen")
    if t.d.exists(text="Don't show again"):
        t.d.tap(text="Don't show again", settle=1.2)
    t.reveal("exitFullScreenButton")
    t.shot("reader_fullscreen_buttons", settle=0.3)
    t.reveal("exitFullScreenButton")
    t.d.tap(id="exitFullScreenButton")


@scene("configure_fullscreen_buttons")
def configure_fullscreen_buttons(t):
    t.settings("Customize Controls", "Fullscreen Buttons")
    t.shot("configure_fullscreen_buttons")


@scene("settings")
def settings(t):
    t.settings()
    t.shot("settings")


@scene("translation_settings")
def translation_settings(t):
    t.settings("Translation & Dictionary")
    t.shot("translation_settings")


@scene("history_and_privacy")
def history_and_privacy(t):
    t.settings("History and Privacy")
    t.shot("history_and_privacy")


@scene("backup_and_restore")
def backup_and_restore(t):
    t.settings("Backup and Restore")
    t.shot("backup_and_restore")


@scene("incognito")
def incognito(t):
    t.reader(CLEAN_PAGE)
    t.menu("Incognito")
    try:
        t.dismiss_snackbar()
        t.d.find(id="actionbarIncognitoIcon")
        t.shot("incognito", settle=3)
    finally:
        t.menu("Exit Incognito")


@scene("reading_direction")
def reading_direction(t):
    t.settings("Reading", "Reading Mode", "Horizontal")
    try:
        t.reader(CLEAN_PAGE)
        t.menu("Reading Direction")
        t.shot("reading_direction")
        t.d.tap(id="button2")
    finally:
        t.settings("Reading", "Reading Mode", "Continuous")


@scene("dictionary")
def dictionary(t):
    t.settings("Translation & Dictionary")
    if not any(node.text.startswith("Installed,") for node in t.d.find_all(id="summary")):
        t.tap_scrolling(DICTIONARY_SETTING)
        t.d.tap(id="button1", settle=2)
        t.d.find(contains="Tap to remove", timeout=180)
    t.reader(CHAPTER_PAGE)
    t.d.long_press(*DICTIONARY_WORD)
    t.d.tap(id="textSelectionTranslateButton", settle=2)
    t.d.find(id="dictionaryWordTitle")
    t.shot("dictionary")
    t.d.back()
    t.clear_selection()


@scene("signature")
def signature(t):
    t.reader(CLEAN_PAGE)
    t.menu("Add signature")
    t.d.tap(id="button3")
    t.shot("add_signature")
    t.sign()
    t.shot("signature")
    t.d.tap(id="button1", settle=2)
    t.shot("place_signature")
    t.d.tap(id="discardAnnotationsFab", settle=1.2)
    t.d.tap(text="Discard", settle=1.2)


@scene("fill_form")
def fill_form(t):
    t.reader(file=FORM_FILE)
    t.d.tap(*FORM_FIELD, settle=1.5)
    t.d.find(id="formFieldInput")
    t.d.type(FORM_VALUE)
    t.shot("fill_form")
    t.d.tap(id="button2")


@scene("home_menu")
def home_menu(t):
    t.home("Library")
    t.d.tap(id="homeMenuOption", settle=1.5)
    t.shot("home_menu")


@scene("about")
def about(t):
    t.home("Library")
    t.d.tap(id="homeMenuOption", settle=1.5)
    t.d.tap(id="aboutRow", settle=2)
    t.shot("about")
    t.d.tap(text="What's New", settle=2)
    t.shot("whats_new")
