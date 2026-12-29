# Changelog

What each released version of `botmaker-sdk` gives you, in the terms a bot author cares about.

This file is **not** the ROADMAP. `ROADMAP.md` is the detailed engineering log — why a thing was built, what
was rejected, what it cost. This is the short answer to *"should I upgrade, and what changes for me?"*, a few
bullets per version, and it is read by two things besides you:

- **`release.sh` refuses to cut a version with no section here** (`check_changelog`, in the decide pass,
  before anything is tagged). If the top section still says `## [Unreleased]`, rename it to the version being
  cut and date it.
- **The whole file ships inside the jar** as `META-INF/botmaker/changelog.md`, so Studio's *Project ▸ Upgrade
  SDK…* can lead with what a release **gives** you before it lists what it costs — read offline, out of the
  jar it already downloads to diff. Whole, not one section: a bot may jump several releases at once, so the
  jar must be able to answer every span ending at its own version.

Sections are `## [x.y.z] — YYYY-MM-DD`, newest first. Versions absent from this file predate it; see
`ROADMAP.md` for those.

## [Unreleased]

- **An explore run keeps to what you wrote of the game.** Your notes of the whole game, of the start screen and of the
  screen it stopped on go to the Reader, which marks a button they forbid as never pressed, even a fight or a free
  gift. Your guard words (`guardWords()` in `Sdk.java`) refuse a press whose name in the map holds one too, not only one
  with the word read beside it.
- **An explore run can leave the game open.** Start *Keep exploring* with `keepGameRunning` true and it never closes the
  game: where it would restart it, it brings it back in front. A payment sheet that stays is yours to close: the run
  waits on it and presses nothing. It needs the bot's launch target.
- **A surveyed area is saved again.** `survey_area` on a new area looked at all of it, then could not write it in the
  bot's Screens.
- **A two-way area with empty corners is surveyed whole.** A talent tree shaped like a star was cut short where a jump
  crossed an empty part. The survey now starts wherever the area stands, its middle included, and goes only where the
  screen shows more: leave the area full of content when you start it.
- **Surveying an area on a phone takes minutes, not half an hour.** On Android 11 and later the survey drags quickly and
  holds before it lets go, so nothing glides on. A capture that comes back all black is taken again instead of saved.
- **An absent mark that hides its own screen is said.** A picture a screen must not show, but which looks like something
  on it, kept a run from ever recognising that screen, while `read_map` with `live` called it fine. It now says so, and
  the map tools no longer propose such a picture as absent.
- **The crew can review a map you made.** Start *Keep exploring* with a goal and `reviewMap` true: as the run reaches
  each known screen that is not said to be all cut, the Reader compares the map with what the screen shows, cuts the
  missing buttons with their verdicts, and says what the screen still owes. It takes one Claude session a screen.
- **A phone's game is never updated by a run.** A bot that follows the latest version updates its game on emulators only;
  on a phone its owner does. A game picked on a phone no longer names a reference device, and `setup
  set_reference_device` takes `none`.
- **`setup add_guard_words(words)`**: the assistant adds words to `Sdk.guardWords()`; only you take one out.
- **A new bot gets its `Sdk.java` again.** Setting a launch target or the game's notes was refused with *cannot write a
  starting value for SETUP_PLAN*.
- **An explore run finds the screens behind a list's rows, those out of view too.** It passed over the rows of a list
  and ended as done with their screens missing. Rows that open different screens are tried each, at most six of a
  view; of rows that all open one kind of screen, one is. A list that goes on past its edge is scrolled by the run
  itself, at most eight times a visit, and stops at its end. No drag starts on a word or on a button.
- **An explore run opens a shop whose button joins buying to another thing done there** (*Buy or trade*), when that
  button shows no price and is on no window over another screen. A button that says anything else of buying (*Buy*,
  *Buy now*, *Confirm purchase*), or whose words cannot be read, is left to you as before. If a payment sheet or
  another app comes up after the press, the run presses nothing on it, goes back and leaves that button to you for
  good.
- **An explore run reads the words of a button, and what is beside it, enlarged before it presses it.** The read of the
  whole screen misses most words drawn on a button, a price among them, and a price nobody read refused nothing. An
  amount with cents (*8.99*, or *SO.99* as it may be read) refuses a press now even when its currency sign is not read.
  A currency sign that only the enlarged read finds counts with a digit beside it, since it may be a coin. Each such read takes about a
  third of a second, and a shop's button whose words are still not read is left to you.
- **An explore run turns the wheel over a PC game's list that a drag does not move.** Such a list was taken as read to its
  end. On an emulator's phone it only drags, as before.
- **A picture cut on a screen that leaves by itself is saved.** A second frame, taken three seconds later, must show each
  cut; when the game had gone on to another screen by then, every cut was refused as one that moves. The answer says
  which screen came. A picture that moves on a screen that stays is refused as before. A stop met again tells the next
  worker what was refused there.
- The launch target lists a command line by its program's name, the whole command smaller under it.
- **Places and accounts are said in words wherever one is picked**: a place, an account and a Google account carry the words
  Studio's pills show, for the phone too.
- **Each account does its own dailies.** What a run did was kept for the device it played on, so a second account on the
  same device found its daily already done. It is kept for the account now, and follows it to another device; a bot with
  no account keeps it for the device, as before. What was done before still counts for every account of that device: a
  daily ends at its reset, and a `.once()` action says *done before accounts were told apart*, with *Not done on this
  account* beside it in Goals, which says whose records it shows.
- **Two runs of one game at once keep each other's done actions.** Each wrote its whole list over the other's.
- **The assistant changes a goal's test and leaves the rest of the goal.** `edit_goals` wrote the goal whole, so what it
  keeps, when it applies and its reset were lost. They stay now, and the answer names them; only a goal that is no
  longer done after an action loses its `within` or `since`, and the answer says so.
- **A screen clicked on 🗺 Screens' map is shown beside it, the map still in view.** The panel has the screen's picture and
  each of its buttons once, listed by the part of the screen it is in: a bar other screens show too, a list that
  scrolls, and the rest. Pointing at a part lights it on both. A click on a button, on the picture or in the list, shows
  its settings: what it opens and whether it may be pressed are changed there, and the rest is under *More settings*.
  *Enlarge*, or a double-click on the card, gives the screen most of the window: its picture big, each button named around
  it with the screen it opens, and the map a strip at the left, where a click shows another screen. *Smaller* or Esc goes
  back. A list that has several pictures opens on the one the screen's picture shows, where it opened on the first. A
  button marked as never pressed is not tried from the panel any more: its ▶ is greyed, and why is said.
- **The middle of 🗺 Screens is always the map: the tabs there, and the bar of ◀ ▶ and names over them, are gone.** ▶ Play,
  ❄ Freeze and a cut happen in the panel's *Screen* tab, which takes most of the window by itself and then goes back to
  its size. *‹ Back* goes to the screen looked at before. A click on another screen in the middle of a cut loses nothing:
  the panel says the picture is kept, with what you drew, and *Go back to it* shows it again. What the bot
  reads on a screen, a number or words, is boxed on the enlarged picture and named under *Read from this screen*. The
  ticks that hid a picture's boxes by group are gone with the tabs: pointing at a part lights it.
- **A button is added, and its picture cut again, with the game off.** *＋ Add a button*, once *✂ Cut inputs*, draws its
  box on the picture kept of the screen. *Cut its picture again*, in a button's settings, gives it a new image: its name,
  what it opens and its settings stay. ↶ takes a button and its picture back together, where it took two steps, and
  brings the old image of a picture cut again back, as long as the window stays open. A website's kept picture is its
  whole page, so it is not cut on: ❄ Freeze first.
- **`Strip`, `Tree` and `Node` are gone: a list or a skill tree is a scrolling area.** A bot that has one is converted by
  Studio's upgrade, through the rules of 1.15.x: a strip becomes a `Scrolling` over the frame holding the same buttons,
  a tree one that scrolls both ways. A tree loses the links between its buttons, their offsets and its drawing. Until
  `survey_area` maps the area, a run scrolls it one way only, so a button to the side of a tree is not reached.
  🗺 Screens' *＋ Strip…* and *＋ Tree…* are one *＋ Scrolling area…*: tick its buttons, say which ways it moves and how
  it is scrolled. The cut form's *A button of a scrolling area*, a button's *Scrolling area…*, `edit_map group` and a
  scroll tried by `try_input` all write one, which `survey_area` then maps. `edit_map link` is refused.
  `try_input` on the field of an area that is dragged now says that it cannot, where it used to look for a picture of
  that name.
  `edit_map` with a scroll never means a button any more, even one whose field has the picture's name: *new_screen*
  opened by a scroll was noted as opened by a press of that button.
- **🗺 Screens draws the map in groups.** Screens that mostly open each other share a box named after the first of them,
  each a small card with its picture and a name you can read. One line runs into each screen, from the one that opens
  it; one arrow joins two boxes, with a number when it opens several screens; the bar counts the links not drawn (ways
  back, and other ways into a screen). While screens are added the groups stay as they are, and a new screen joins the
  group that opens it: ⋯ ▸ Tidy works them out again. **Fit** never shrinks a name below 11 px: a big map then scrolls
  down. The Layout menu, *All links* and *Other ways* are gone. A bot also carries about 8.4 MB less: ELK, EMF, Xbase
  and Guava are no longer dependencies, so a bot that used one of them by the way must now declare it.
- **🗺 Screens shows how a screen is joined to the others.** Pick one: the screens it opens turn blue, those that open it
  orange, each with the picture of the button pressed, and the rest dims; the panel lists them under *Goes to* and
  *Comes from*. Shift-click a second screen for the way between the two, numbered on the map and listed in the panel,
  with *⇄ Other way round* and *🧭 Go there now*. A card says how many of its buttons were never pressed (*3?*) and
  *no way back* when nothing leads home from it; a line whose button failed is red.
- **🗺 Screens fills in while a run explores.** ▶ Keep exploring, *What to map* and ■ are in its bar, which says how long
  the run has gone, how many screens are new and where it is. Each card says whether its screen is done (✓), in progress
  (…) or needs you (!), the screens the run added are marked *new*, a ring shows where the run is, and a dashed card
  stands for a screen it found that is not on the map yet.
- **Screens your bot met that the map lacks show on the map.** Each is a dashed "?" card beside the screen it was reached
  from, with a small picture, how the bot got there, how often and when. *＋ Map this screen* presses its button when
  that is free and starts the marker cut; *Ignore* keeps the card off until the screen looks different. ❔ Unknown is
  gone from the left edge. The picture is too small to read, fields, addresses and numbers are painted over, and nothing
  is saved while a secret is being typed. Games played in a window now have these cards too, not only apps.
- **🔭 Explore is gone from 🗺 Screens' left edge: the run is beside the map.** The panel at the right has two tabs,
  *Screen* and *Run*. A run that starts opens *Run*: the game live, who works on what, for how long and why, then its
  events, the crew's logs, what waits on you and the summary. A click on a screen goes back to *Screen*. The bot's
  other live runs are chips above the game there, as they were in Explore.
- **Goals is gone from 🗺 Screens' left edge: it is a tab beside the map.** Every goal is listed, plan by plan, and opens
  to the buttons that do it, in the order a run tries them. Click one and the map itself shows its way, numbered from
  where the game is, or from the game's first screen while that is not known; with no way, the line says from which
  screen it is missing. The small map of the old page is gone, and there is no plan to pick first. A goal's or a
  button's ⋮ changes its order, as a drag does.
- **Goals shows every goal of the bot, and how it stands.** A goal's state is told from the last values a run read,
  with their age: *met, read 5 min ago*, *not met*, or *was met, read 3 h ago: too old to count* once a run would read
  it again. A goal an action needs, one of another plan, one in no plan and one Studio cannot read each have their
  card, and the cards stay when the bot has no plan or its actions wait on each other in a circle.
- **A goal and an action's reason are said in the same words everywhere.** The assistant's `list_goals` says what a goal
  checks (*Progress › gold at least 100*) where it said *written by hand*, and a run's report uses the Goals tab's
  phrases: *after GOLD (2 actions)*, *waits until 12:50*, *blocked: done for good*.
- **`Setup.overlay()` replaces `popup()` and `panelOf(…)`**, with `notOverlay()` and `isOverlay()`: a screen shown over
  another one. The old words still work, deprecated, and *Upgrade SDK* rewrites them. No bot redoes its setup for
  `popup()`; one that uses `panelOf(…)` does it once.
- **A window a button opens is a place your bot can be on.** Give an overlay its way in, `.overlay().from(HOME.item)`,
  and `Navigate.to` goes to it, leaves it open, uses its buttons, and closes it back to whatever page it was opened over.
  A plan does an action on it the same way, then goes on with the page under it.
  An overlay with no way in is closed wherever it shows, as before. Two things change for a map that already has one with
  a way in: `Navigate.where()` answers the overlay, no longer the page under it, and after `Navigate.press` opened it, it
  stays until the next step leaves it. Only `Navigate` keeps it open: after a click by hand (`ImageClicker`), the next look
  still closes it.
- **A window your map does not know no longer sends the bot round in circles.** When the game shows no screen of the
  map, a run presses one of the map's close buttons as before, then, on Android, Back: once, only when the game had time
  to load and holds still. If the window goes, the run goes on and warns "An unmapped window covered Home; Back closed
  it: map it." If it stays, or the game has no Back (a desktop game, a website), **the run now ends**, says what it
  pressed, and keeps a picture of the window to map it from. Before, it restarted the game and met the window again.
  This holds for a wait that times out (`ImageWaiter`, `Text`) on a window the map lacks too: a bot that works on such a
  window by hand maps it, or turns `PopupGuard.enabled(false)` around that step.
- **The assistant maps a window as an overlay, whatever opens it.** `edit_map set_kind` takes `overlay` in place of `popup`
  and `panel`, and `crop_pictures` and `place_pictures` take `overlay` in place of `popup`. An input that opens a window is
  now written as its way in, where it was only noted, and `which_screen` says the page and the windows over it. `read_map`
  points at pages that look like windows over the page that opens them, and at an overlay with a `backTo`.
- **Screens shows a window under the button that opens it.** Such a screen says *window*, stands in the map under its
  opener, and *Go here* walks to it; one the game opens says *opens by itself* and stays apart. The ⋯ menu has one tick for
  both, *A window over a screen*, in place of *Popup* and *A panel of*. ❄ Freeze says "Mailbox, with Reward over it", and
  what you cut goes to the window in front. A plan's input picker offers the inputs of a window a button opens.
- **What a run may press next is told right.** The list Claude judges a run by also held the presses the run leaves to
  you, and some it had already made. The first now have a list of their own, and the others leave it once made.
- **Keep exploring no longer walks in circles.** Over its time, a screen with one ranked press left called the run back
  from every other screen, and sent it away again with nothing pressed. That press now waits until the other screens
  are done, and the same walk with nothing pressed is made three times at most, whatever its cause.
- **Map a game by playing it.** ▶ Play, beside ❄ Freeze in Screens, shows the game live: click its picture and the click
  goes to the game. When a new screen opens, BotMaker asks its name and which button you pressed, both filled in when the
  game shows them. Going on playing keeps the answers, and Undo takes the last one back. It finds the button's box around
  your click and the screen's marker by itself, and asks you to draw either when it cannot. *Mark without pressing* notes one that
  spends gems without pressing it. A press held down is a long press of the game, noted as long as you held it; a drag and
  the wheel scroll its lists. *◁ Back key* presses Escape, noted when it is the way back. *Type into the game* sends what
  you type, which is never noted. For a game in a window (holds, drags and the wheel on Linux only so far); a phone or an
  emulator still goes by ❄ Freeze and ✂ Cut.
- **Playing notes windows too.** A window that leaves the screen behind it in view is asked about as one, "Did it open
  over Market?", ticked when Market is still seen behind. It is kept with the button that opens it, or as a window that
  opens by itself when you pressed nothing. Its close button is its way back, whatever screen it was opened over.
- **Playing can save a picture before and after each press**, to check how well BotMaker reads a real game. It is off
  each time Screens opens. The pictures stay on this PC, outside the bot; the window says where, and deletes them.
  Nothing is saved while you type, nor of a screen you typed on. Untick it before you sign in: a sign-in page is not
  always recognised.
- **An empty map asks which game.** Screens shows a picture of each open window, emulator and phone: one click makes it
  what the bot watches and starts playing it. *My game is not here…* opens the whole chooser. A bot whose map has begun
  has *▶ Play the game* beside its graph.
- The capture source chooser calls a monitor *Monitor*: its *Screens* tab was easily taken for the game's screens. It no
  longer offers BotMaker's own windows whose title does not say BotMaker, such as Screens itself.
- **A Home button on every page is a way the bot can take.** A button leading up to a screen the page is reached
  through, beside the page's own way back, was only written in the page's notes. It is now a way into that screen, by
  the crew and by *Leads to…*, and a walk goes home by it in one press. The first screen stays the first.
- **A frozen picture in Screens belongs to one screen.** Another screen picked puts it away, and ✂ on a screen never cuts
  on another one's picture; a picture holding cuts not saved stays, and says whose they are. ❄ Freeze picks the screen
  the game shows. A picture of a screen that owes its marker offers that marker's cut first, not a new screen.
- **✓ Every input is cut**, a button in Screens' panel, ends a screen mapped by hand: until now only the assistant could
  say it, and such a screen stayed "not all cut".
- **A bot's first screen has its own tab.** Screens opens on *First screen* while the map is empty: ❄ Freeze there, name
  the screen, cut its marker, all on one line. The panel's name field, whose cut button led nowhere, is gone.
- **The board draws the whole shot.** The lines over it took room and left a wide game's bottom buttons under the window's
  edge, *Fit* included.
- **A screen a ▶ Try opens is named before its marker is cut.** The title read on it is offered; it kept the name of the
  button that opened it. Renamed, a screen keeps its tab.
- **Screens says what an action did, in a line or two**: "Shop is on the map, opened from Home. Cut its marker next." It
  showed the assistant's whole answer, which is under *Details* now. ❄ Freeze clears the last answer.
- **Cutting says what to drag**, and a game window, which has no app tree, leaves the board its whole width. On a narrow
  board the cut buttons wrap: their words were cut to "...".
- **Keep exploring no longer writes a screen from a tree that says nothing.** A game drawn on one view (Unity's "Game
  view") reads the same tree on every screen. A screen of it the map lacks is now a stop with its picture, for the Reader
  to cut; Android's own pages and sheets over the game are still written from their tree. A view the app draws on never
  marks a screen.
- **Keep exploring presses a game's free buttons itself, however they are found.** Before, it pressed only the buttons a
  tree finds. One found by its picture, its words or its spot is pressed when the game shows it, under the same guards. The
  screen's markers say what the press did: a way, the same screen, or a new one, a stop with the frames before and after.
- **The crew's Reader draws a game's screen in pictures.** It names the screen, cuts its marker, its buttons and its way
  back, and says which buttons a run may press alone. A cut that a frame taken three seconds later does not show once, where
  it was cut, is refused; so is a rank of a button the map does not hold, with the names it does. The Reader is told by how
  much its frame is shrunk, so its cuts fall where it means them.
- **A Reader that ends without settling its stop no longer leaves the run waiting.** The try counts as failed: the stop is
  given again, up to three tries, then left for you, and the run goes on. A Reader that cannot settle one says why.
- **The crew keeps to its own bot.** Opening another bot in Studio while a crew worked sent the workers' calls, their
  edits included, to that other bot. It needs this version's `botmaker` command and BotMaker core too.
- **The crew goes on when you switch Claude accounts.** Stopped by a usage limit, it looks every 15 seconds at which
  account is active, and starts again at once under another, without waiting for the limit to end.
- **Keep exploring starts a game's fights and claims its free gifts.** The Reader left those buttons to you; it now says a
  run may press them alone, so a run can use up a daily fight or claim a reward early. One that costs something or shows a
  price is still never pressed.
- **On a test account, Keep exploring presses an item's button that shows no price.** Say so when starting the run, with
  its argument `testAccount`; it is off unless given, and such buttons are then left to you, as before. One that shows a
  price, or says it buys, spends or pays, is still never pressed.
  The bot's map keeps such a button as never pressed, with a reason that says so, and no run on another account presses
  it. A button that confirms, accepts or takes something (Confirm, OK, Get, Claim) is left alone on a test account too,
  whatever the Reader said of it, unless the screen says it is free: a run took an item by its window's Confirm.
- **Keep exploring maps a window as an overlay.** The Reader marks one that leaves the screen behind it in view, whatever
  opened it, and gives one that opened by itself no way in. A website's dialog or menu opened by a press is an overlay
  too, where it was a page. A page with one of its tabs selected is a page, where it was a popup when no press led to it.
- **A popup over a screen is no longer taken for that screen.** A popup that darkens what is behind it leaves the
  screen's title in view, and *Keep exploring* noted that the press changed nothing. When the screen stays darker for a
  few seconds after a press, the run now stops for the Reader to draw what opened, and restarts the game when it was
  left open undrawn. Still missed: a popup that darkens nothing, one that fades in after the press has settled, and any
  over a screen with no picture marker or none but the pressed button's.
- **A popup the Reader draws without saying what opens it still gets its way in.** *Keep exploring* closed it as one that
  opens by itself, each time its button was pressed, and noted nothing: the bot could never go there. The button that met
  it when it was drawn and meets it again is now its way in.
- **A back button the Reader cuts is free at once.** It was cut with no verdict, so *Keep exploring* started a second
  worker on each new screen only to say so.
- **A stuck run says what it waits on.** *Keep exploring* and *Discover* blamed "another window" for every run that
  ended stuck, even when it waited on presses left to you; the last line of the log now names them.
- **A map with no verdicts no longer holds a run at its start.** *Keep exploring* asks which buttons it may press one
  screen at a time, when it gets there, and starts moving after the first. The crew's workers read one screen of the map
  at a time too, from a list of its names, so nothing they read is cut short.
- **The crew does not start on another version's tools.** Before its first worker, a run asks BotMaker which tools it
  serves. When one the crew needs is missing, no worker starts, the run says which version is served and which it needs,
  and goes on without the crew. Each worker is offered the tools of its role only.
- **A run that ends *Unreachable within the caps* says why.** It names each button it did not press, with the reason.
- **A run's trace no longer holds what a bot types.** Calls to `Keyboard.type` and `Navigate.type` are left out of it,
  since the text can be a password.
- **`Pick.untilNone()` says when it was ended early.** Ended by its fifty presses, by the walk's time, by the run's stop
  or by a screen that could not be captured, the press answers `NOT_NOW` with how many times it pressed. It answered
  `DONE`, as if nothing was left to press.
- **A walk that a popup ended says where it got to.** It answers the screen the game was on and those it walked, not the
  one it started from.
- **A screen is never named after a type its file uses.** Every type of the map and of the plan is kept from a new
  screen's class (`GroupScreen`, not `Group`), as are the files beside it (`Pictures`, `Goals`). Only eight names were.
- **Smaller faults.** A run's card has no picture when what is on the screen could not be read. An action's record written
  by a newer BotMaker is kept until the action is done again. Moving on to another website while the first closes no
  longer hangs.

- **Clicking a group of pictures reads the screen once, and stops when the bot does.** `ImageClicker.clickAny` and
  `clickAll` on a group, `ImageFinder.findBest` and `findAll` look for every picture of the group on one capture. The
  click-all forms stop at the next click when the run is stopped, and answer how many they really clicked.
- **An emulator has one connection, whoever asks.** Studio's tools each opened their own and left it open. A connection
  that dropped is closed before another takes its place, and an instance now at another address is reached there.
- **An emulator that refuses the bot's size or look part way gets its own back at once.** It stayed half set until then.
- **A bot run after another in the same process launches its own game.** A launch target set in code counts once the run
  has begun: one set before it is forgotten.
- **A game that hangs again is given its full time again.** The wait before a restart counts from the "isn't responding"
  now up, not from an earlier one the game came back from.
- **Smaller faults.** Going home, starting an app or bringing one in front waits for a new frame. A region that starts
  outside its window keeps its far edge where it was asked. Text is matched without its case the same way in every
  system language. What watches a run and fails is said once in the log.

- **An exploration that could not be told to park, stop or go on is not written as if it was.** A park and a stop are
  asked for again until they are written, and the log says so. A stop the run settled itself, whose answers are in
  the bot, is parked rather than left open with nobody on it.
- **An exploration's tools say when the run was not told.** When a resume, a stop, a fault, a question's park or a *done*
  could not be written in the run's folder, the assistant's tool refuses and says the run goes on as it was; it used to
  answer as if the run would take it.
- **Replacing a picture in Manage Pictures says what was left as it was.** When its constant is written by hand, the
  window says so under the list, as the assistant's tool does. Forgetting templates whose file is gone counts only those
  forgotten.
- **A picture's name starts with a letter.** `1up` or a lone `_` was saved as a file no block could name; the window, the
  capture and the assistant now ask for another name. `crop_pictures` says it before it cuts any of its boxes.
- **Importing templates says what it left out, and why.** An entry that is no picture, or is larger than 20 MB, is named
  and left out; an archive of more than 200 MB imports nothing. When its count of frames does not read, the pictures come
  in still, and the report says so.
- **Manage Pictures and its tags are lighter to draw.** Searching, sorting and scrolling no longer read the bot's Java
  again for each picture, and a picture's tags are found whatever the case of its name.
- **An overlay hidden and shown again stays above a fullscreen game,** as it did the first time.
- **Capturing an object waits for your last stroke.** ✓ Capture is off while a stroke is being worked out; it used to take
  the object as it was before it.
- **A goal's keep leaves no unused fact.** The assistant's `edit_goals` checks that it can write the goal before it adds
  the kept fact, and says the fact is there when the goal is refused after that.
- **The Screens window keeps the notes you type for each screen** while you look at another one, until you save them. When
  the notes changed meanwhile, the box says so, shows them, and *Take the map's* puts them in place of yours. A save that
  was refused no longer loses what you typed.
- **Resume and Ignore under *For you* say when your answer could not be written,** instead of coming back without a word.
- **Add secret… asks before it replaces one this PC keeps.** The same name replaced the old value without a word. When
  the list of secrets cannot be read, the menu says so, and nothing is written over it.
- **The Accounts window keeps what you type.** A note is written when the window closes, and a password set, replaced or
  forgotten leaves the name, the links and the note you were typing for a launch target's account.
- **A setting BotMaker cannot read is shown as written.** The backend and renderer pills and the row of button states
  showed the first or the usual choice instead.
- **The place menu opens at once** and lists this PC's places when they are read, or says why they were not.
- **The Running tab hidden and shown again during a slow reading goes on reading.** The two readings shared their
  connections, and one could close the other's.
- **Connect a phone says when an address could not be saved or forgotten.** The press did nothing and said nothing.
- **Keep exploring, restarted on a rebuilt SDK, has what was left of its time and presses when it held the fault.** It
  started again with all of them at each restart. One you start with a budget of its own has all its time and presses.
- **A goal's mark is read in whole words, and has three characters or more.** `set` was seen in "Settings", and the run
  ended as if its goal was reached.
- **What a press did on a website is said by the address alone** when it left the site or was not let through, without
  the `?…` and `#…` that follow it.
- **The assistant's keys all come up again when a press fails or is stopped.** A modifier could stay held in the game.
- **A text step stopped before it types says that nothing was typed.** It said the text was in the field.
- **launch_game tries again after a private display that failed to start.** It went on answering that one was still
  coming up. In the same way a setup that fails to be made again says so in setup's readiness, not the step it was at.
- **A run keeps the parameter groups BotMaker gave it when the SDK finds none in your bot**, so a part
  (`Params.get(Login::email)`) still reads.
- **On a slow game, a walk types a text and drags once.** When the next screen took longer than its step's time, a field
  that keeps what it holds got its text twice, and a password's field ended the run. The walk now waits once more
  instead, and goes on from the screen that shows. A press of a password's field is not done again either.
- **A picture cut again at the same place is matched as it is now on a re-lit screen** (`Shade.relit`). BotMaker went on
  looking for the old cut until it was restarted. It also keeps what it learned of the 256 pictures last used, no longer
  of every one it ever read.
- **A PNG of 16 bits a channel is matched like any other picture.** Some design tools write one, and it could not be
  compared with the screen.
- **A popup closed by Android's Back is waited for.** One still fading out was said to have no way out. One still shown
  after the wait gets Back once more, since the first may close only the keyboard; one that stays after that ends the
  walk with that reason.
- **When the game says a way can't be used now (`spentIf`), the next way is pressed at once.** The press was kept as a
  failed one, so the next way waited for the retry, 30 minutes unless you set another.
- **A check that compares what a screen shows with a value your bot keeps** (`Need.when(…).sameAs(…)`) **is settled by
  one press.** The run waited for the kept value to be read again, which no screen does, and pressed again.
- **A wait for a picture, a text or a colour to go no longer ends because the screen could not be read.** With no frame
  (the window closed, the emulator did not answer) it goes on, and times out if none comes back. In the same way
  `ImageScroller` says "it moved" only when it saw it.
- **A search for a picture whose file is missing or is no image now stops with an error that names the file.** It
  answered "not found", so the bot waited for a button it never loaded. In a group it is one error line for each such
  picture, and the others are still searched for; a look-alike that cannot be loaded lets no picture win against it.
- **A random click lands anywhere in the middle half of a match.** It only landed in the top-left quarter, and just
  outside a match of one pixel.
- **A run with no plan starts a desktop game again when its window is gone and it no longer runs.** It said it did, but
  went on looking for the window. A minimized game is left alone.
- **A run or a try of an Android game stops with "No emulator runs. Start one."** when its launch target names no emulator
  and none is running. It launched nothing and played on your desktop. A computer's only emulator is still started for
  you.
- **Cancelling the delete of a picture leaves your bot as it was, to the byte.** The question took the picture off its
  screens and put it back; it only reads now. The delete itself is one step of the
  undo, and one that Studio refuses says why and leaves the screens as they were.
- **A picture whose constant you wrote by hand is not renamed**, and 🖼 Pictures names it. When the constant was renamed and
  its file could not follow, it says that, rather than "Not renamed".
- **Moving the uses of several pictures to another one is all or nothing**, and so is a change of the screen size: the
  pictures and digits cut at the old size are marked with it in the same step of the undo, and one that is refused leaves
  the size too.
- **A run's log names a launched program and how many arguments it was given**, not the whole command line.
- **🗺 Screens goes on following your bot after you look at another one.** Come back to the bot and its window has what
  changed meanwhile, then follows the map and the runs again; it stayed as it was until you closed it. While another bot
  is in front it reads nothing, and neither do its Goals, Explore and Elements views.
- **✕ on a screen's words takes off that row alone**, when the screen is told by the same words in two places. The
  assistant's `remove_text` asks which one, naming each with its place.
- **A screen's words are kept when they are its last marker, or when another screen's shot shows what would be left**, as
  its pictures already were.
- **The marker of a screen that ▶ Try opened is cut on that screen's own shot.** It started on the frame frozen before the
  try, when there was one. If you have cuts or unsaved ticked rows on that frame, they stay, and the panel tells you what
  to do.
- **Opening a missed frame no longer drops the cuts you are drawing.** It is refused until you save them or stop cutting,
  as ❄ Freeze is.
- **◉ Watch and ❄ Freeze no longer stay stuck when the game can't be read.** The board says what failed, and your cuts are
  kept. ◉ Watch longer in the cut form does the same.
- **A game, capture source, picture, key or mouse button that could not be written is no longer shown as picked.** The
  block keeps showing what your bot holds.
- **Deleting the downloaded apps installed nowhere asks first, and names the files.** A game kept on a reference device
  counts as installed there, so the file its game layer is rebuilt from stays.
- **Accounts merged into one keep the game accounts that sign in with them.** A game's account that signed in with the
  merged address now signs in with the account kept, in the Accounts window, in a deal and in an export. Links left
  behind by an earlier merge are read the same way.
- **Removing an account that a game's account signs in with says so first**, and names it. The assistant's `accounts
  remove` refuses it until the link is changed.
- **Editing a game's account keeps its place in the accounts**, so the account a single run is dealt stays the same.
- **The time you take to type a code in BotMaker's dialog no longer counts as the sign-in's.** You have 15 minutes, as
  for a question on the emulator's screen; after 5 the sign-in stopped.
- **A new emulator instance no longer starts with the Google accounts of a deleted one of the same name.**
- **A game VM that doesn't answer is no longer shown as shut down.** Its window and the source picker say that they
  couldn't tell whether it runs, *Shut down* stays available, and its automatic shutdown leaves it as it is meanwhile.
- **A refused map edit no longer leaves half of itself in your bot.** Renaming a screen and moving the start or the
  ready mark now write all of their changes or none. A readout or a list's shape needs several steps, each using the one
  before: when a later one is refused, the answer begins with "Written in part" and says what is in the bot.
- **A look can be named in any script.** A look named `夜` was taken for the screen's plain look, and its picture replaced
  the screen's own.
- **A screen's shot is always a file of the bot's resources folder.**
- **Launching a game whose launcher isn't installed says so on Linux and macOS**, where a Steam or Epic launch, or
  Steam's *Install it*, could report success with nothing opened. Heroic's games are also found on Windows and macOS.
- **Applying a Google account keeps the time zone and language you configured.** Signing in sets the emulator to this
  PC's, and they stayed until the next Apply. The Emulators window now puts yours back after the last sign-in, and the
  operation's line says so. The language shows from the emulator's next start.
- **An explore run's helpers no longer act on the game it plays.** `edit_map learn_interactions` holds and presses
  buttons: sent through `apply_edit` it is now refused, with why. An edit still waiting when its run ends is left
  unwritten, as `apply_edit` says, where the next run could write it.
- **The run's log says how much was typed, not what.** On the desktop and on an emulator, `Keyboard.type` and a
  text field a run fills write a line like `type 12 characters`.
- **A text an emulator cannot type stops the step and says so.** Android's text input takes plain letters, digits and
  signs only: `été` typed `t` and your bot went on. It now fails, saying how many characters it could not type. A `%`
  followed by an `s`, as in `100%sure`, is typed as written, where it became a space.
- **A check on a part of a fact waits for the fact.** `Need.when(Shop::price).atLeast(5)` answered from the method's
  body before your bot had read the `Shop` fact, or once its reading was too old. It now answers unknown then, and a
  plan goes to read the fact first.
- **A number beside a word is read as that number.** A readout showing `10 min` gave 10,000,000 and `5 Keys` gave 5,000,
  because the word's first letter was taken for a multiplier. `K`, `M` and `B` now multiply only right after the digits
  and with no letter after them: `5K` is still 5,000 and `1.2M` 1,200,000, but `3 B`, with a space, is 3. This is
  `Navigate.number`, and a number in a fact or a list's row.
- **`Mouse` and `Keyboard` act on the source your bot captures.** With an emulator or a website as the source, they
  pressed your own desktop. Clicks, holds, scrolls, text and single keys now go to the emulator or the website's page;
  drags and double clicks go to the emulator. A long scroll on an emulator is made in several swipes, none past its edge.
- **What an emulator or a website cannot do now throws**, with the name of the call: `Mouse.move`, `down`, `up`,
  `rightClick` and `middleClick`, `Keyboard.press`, `release` and `hold`, keys held together, a key Android lacks, a
  website's drag or double click. **Update a bot that calls one there**: `Mouse.hold` with the left button for a long
  press, `Keyboard.tap` for a key.
- **`ImageWaiter.waitAndClick` clicks the source it searched**, as `ImageClicker.click` does. On an emulator the picture
  is tapped there. The live view shows the click.
- **A click inside a window that is not open throws "The window is not open."** It landed in the desktop's top left
  corner. Check `isPresent()` first if your bot may run before the window does.
- **`Mouse.drag` always lets the button go**, even when the drag fails on the way, and does nothing when one of its
  points is missing.
- **A game VM's shutdown settings are kept.** *Shut it down when Studio closes* and *when nothing has used it for*, in
  the `vm()` editor, were never saved. They are now saved, and apply, as you change them.
- **Closing the Choose capture source window changes nothing.** Its ✕ wrote the source it had marked, often the whole
  desktop, over your bot's. Only *Select*, *Use*, a double click and a window picked by *Launch and pick* write one now.
- **The source you click stays picked.** The bot's old source took its place when its tile was listed late, or again
  after ↻.
- **`Game.isRunning(name)` needs the program's whole file name**, as `Game.kill(name)` does. **Update a bot that passes a
  part of a name**: `Game.isRunning("Firestone")` is false now, `Game.isRunning("Firestone.exe")` finds the game.
- **The Runner menu knows the Android games that are installed.** A game your bot supports on any emulator was greyed as
  "(not installed)" even when an emulator had it, and the toolbar and the Game window showed its package name and no
  cover. It can now be picked, under its name and with its cover.
- **A second press on ▶ Launch no longer starts the game twice.** While a game comes up, every launch button of the
  project waits: ▶ Launch, ▶ Launch now, the Game window's ▶ Try and the source picker's ▶ Launch. They work again once
  it is up, or could not start.
- **Apply in the Emulators window writes every setting you configured.** FPS, CPU cores or root on a new LDPlayer
  instance was skipped, and the window said there was nothing to apply, because LDPlayer names them only once they are
  set. They now count as changes, shown as "not read → 60". *Popups and Gemini off* is applied too, once the instance
  has been read while running, and *Undo* turns the popups and Google's apps back on. The assistant names the settings
  that were not read and that Apply would write. *Undo the last apply* goes past one whose old values were never read,
  which it could not take back and which hid the ones before it.
- **`Game.kill(name)` and a `bottles:` target need the program's whole file name.** A part of a name, or of a command
  line, could stop another program. **Update a bot that passes a part of a name**: `Game.kill("Firestone")` stops
  nothing now, `Game.kill("Firestone.exe")` does.
- **A bot leaves your phone as it is.** Starting a game or a run on a real phone turned off Gmail, Maps, Photos and
  other Google apps, the assistant and autofill, and gave the game every permission it asks for, for good. It no longer
  does. Nor does a run press *Allow* there: when the game asks for a permission, answer it yourself. It no longer
  changes the phone's screen size, density or look either, and its log says so once. Do Not Disturb is still on for the
  run's length, and put back as it ends. Emulators work as before. A phone that an earlier version changed is not put
  back: turn those apps on again in its settings.
- **An explore run is stricter about what it presses.** On its way to a screen it no longer goes through a button marked
  *never*, one with no verdict yet, or one it refused earlier in the run. A screen reached only that way is left to you,
  and the run says so. A price is looked for beside the place really pressed, whatever finds the button: its picture, its
  words, an area, a grid's cell or a place beside a picture. When the button is not found, a price anywhere on the screen
  refuses a *free* press, and so does text that could not be read. Expect a few more refusals: mark the button *spends* or
  *never* to settle one. The same goes for a button it only passes by for the first time, and for what closes a popup. When
  a popup's own button is refused, the run tries the usual close button, then Android's Back. When nothing it may press
  closes the popup, it stops and leaves the popup to you; with no answer it restarts the game once, then waits. Give the
  popup's button a verdict to settle it. A button in a list is judged once the list has scrolled to it, by what is beside
  it there. A button already let through is judged again when the picture beside it has changed, so a price that shows
  later refuses it too. A bot's normal runs press and close popups as before.
- **A fix that compiles but does not load no longer ends an explore run.** The resume is refused with the error and its
  line, and the run goes on with the bot as it was before the fix.
- **A game is named by its Android package name everywhere.** The Emulators window's game dialog adds a game only once its
  package name is one. In an imported configuration, a game whose name is not one is left out and counted as not
  understood, and the others are read; on this PC, such a game is kept as stored but not used.
- **A run is given the cookie file of the private display it joins.** A Xephyr display now takes only its session's own
  programs, so ▶ Launch hands a bot the file with the display, as the run property `botmaker.session.authority`.

## [1.15.2] — 2026-12-23

- **A run no longer trusts a video stream that stalled.** On an emulator a run reads its screen from a video stream. When
  that stream stopped while the screen went on, the bot kept seeing the old page: a Google sign-in stopped on the
  password page it had already passed. After a second without a new picture the run now compares the stream with a
  screenshot, goes on from the screenshot if they differ, and starts the stream again.
- **An account book that cannot be read is said, never taken as empty.** A run was started with no account, and failed
  later on a sign-in page's first field. Now it does not start and says why, and the account lists show the reason
  instead of the accounts.

### Changed

- Built against botmaker-shared 0.14.1 (was 0.14.0).
- Built against botmaker-session 0.12.1 (was 0.12.0).
- Built against botmaker-plugin-host 0.17.1 (was 0.17.0).
- Built against botmaker-plugin-basics 0.15.1 (was 0.15.0).
- Built against botmaker-plugin-parent 0.10.1 (was 0.10.0).
- Built against botmaker-java 0.8.0 (was 0.7.0).

## [1.15.1] — 2026-12-22

- **The SDK loads in a bot again.** 1.15.0 split the SDK in two jars that both had classes in the same packages, and
  BotMaker refuses such a library, so no bot could use it: go from 1.14 straight to this version. The plugin's classes
  have packages of their own now: `@SdkValue` is in `api.values`, `Ask` in `api.ask`, and the exploring runs
  (`Discover`, `ExploreMap`, `KeepExploring`, `SetupWalk`, `WalkToScreen`) in `api.explore`. Studio's upgrade rewrites
  a bot's imports; nothing else about them changed.
- `Bot.startGame()` and `Bot.restartGame(int)`, the start and restart BotMaker's own runs use. The menus do not offer
  them: `Bot.run` starts and recovers the game itself.
- **A run looks for pictures where Studio keeps them.** The SDK's new coordinate names new folders in a bot and on this
  PC, and the SDK still read its former ones: a picture cut on the new version was not found by a run, an exploring
  run's journal was not the one Studio showed, and the explore crew's workers asked for tools under names that were
  gone. BotMaker moves a bot's files to the new folder.

## [1.15.0] — 2026-12-21

- **The plugin's glue covers more of the library** (2026-12-20): Studio's *Fix the easy ones* wrote 119 of the gaps
  the plugin engine found, `Ref` constants in the new `plugin/LibraryRefs` and shapes in `CaptureTypes`, `HostTypes`,
  `ScreenTypes` and `SettingsTypes`; what is the author's call (palette choices, shapes with no accessor per part) is
  left. Six of its shapes are gone again (2026-12-21), as `plugin validate` refused them: `Button.of` and
  `TextField.of` (a `Finder`), `HostReferencePc.of` (a `PcSettings`), `MapLaws.of` (a `MapForm`) and both
  `ScreenGraph.of` (a `MapScreen`, a `MapGroup`) hold a part no plugin declares, so no host could write one.
- **The SDK's showcase** (`SdkShowcase`): the plugin window's *Looks like* tab draws the SDK's types in a bot holding
  three pictures (`CAMP`, `CLAIM`, `BACK`, from `showcase/images/` of the plugin jar), a screen map of one start screen
  `HOME` with a button on each, and `Button.of(Pictures.CAMP)` in a `Button` slot.
- **The library is plain Java.** `sdk` no longer depends on the plugin contract and carries no palette annotation;
  what Studio's menus offer, hide, label and fill, and what a run's trace leaves out or marks as read off the screen,
  is the plugin's `SdkPalette`. The menus offer the same calls as before.
- **The map's edits of a button, an input and a screen's setup follow what each call means.** Setting a gesture or a
  hold ends a drag, a drag keeps the gesture, and a verdict replaces the one before. A popup, the start screen, a
  panel and a tab clear each other the way the screen's kind does, and *no popup* only takes `.popup()` off. Every
  other call the bot wrote stays as written. An edit that only takes calls off (no drag, no place, no typing, no
  notes, answered by the bot) is no longer checked against the value; an edit that writes a call still is, and falls
  back to appending the call.
- **The SDK is two artifacts: a library and its plugin.** `com.github.BotMakerDev.botmaker-sdk:sdk` is what a bot
  runs on, and it names no Studio type except the palette annotations. `com.github.BotMakerDev.botmaker-sdk:sdk-plugin`
  is what Studio shows. Its former coordinate, `com.github.BotMakerDev:botmaker-sdk`, is in its pom, so Studio's
  upgrade moves a bot over to the new coordinate. Packages keep their names, so a bot's imports do not change. The run
  entries of exploring (`Discover`, `KeepExploring`, `ExploreEntry`, `ExploreMap`, `SetupWalk`, `WalkToScreen`), all of
  `internal.explore`, `@SdkValue` and the deprecated `console.Ask` are in the plugin. The plugin's palette is the
  library's `@Palette` classes and its own.
- The plugin depends on plugin-basics at its new coordinate,
  `com.github.BotMakerDev.botmaker-plugin-basics:basics-plugin` (2026-12-19).
- **One version and one set of pins for both.** Both module poms name the repository's pom as their parent, which
  carries the version and every upstream pin, so a release moves them together. A published module pom has no parent.

- **The run reaches its host through the SDK's own seam** (the first step of splitting the SDK into a library and a
  plugin). A run's lines, card, locks and questions go through `internal.host.RunHost`, which the plugin fills with
  the contract's channel, locks and `Ask`. Nothing changes in a bot. A run that nobody hosts still writes on the
  console. `LibraryLayerTest` lists the classes that still name a plugin type.
- **The library reads the bot's marked values through that seam too.** The plugin reads every `@SdkValue` method and
  parameter group (`plugin/run/MarkedValues`) and hands the run what they say (`BotMarks`); this PC's values (done
  records, picked windows, Google reads, the reference PC) reach the run as `RunHost` values, declared in the
  plugin's `SdkRunValues`. Nothing changes in a bot.
- **Removed:** `SignIn.typeEmail`, `typePassword`, `typeCode`, `signedIn` and `refused`, deprecated in 1.14.0 for the
  sign-in bot's own mapped steps.

- **`Button.lines(Area)`** (2026-12-18): a list whose rows are words only, with no picture of their own (Google's
  device sheet), is a repeated button whose copies are the lines read inside an area measured from a picture:
  `Do.pressFirstSaying(SignIn::codeDevices, Button.lines(Area.of(Pictures.SHEET_CORNER, -9, 0.2, 10, 14)))`. A line
  counts when its middle lies inside; the area is read only while its anchor shows, so a closed list has no rows.
- **The learned list** (2026-12-18): when a `@Choices` class names a fact for a `pressFirstSaying` parameter
  (`Choice.from(Seen::devices).ranks(Account::codeDevices)`), every rows read on the screen adds the new ones to that
  fact, after those it holds, so it lists each row the account ever saw. A tool's look adds nothing.
- **`Do.pressFirstSaying(order, rows)`** (2026-12-18): presses the row of a repeated button whose words come first in
  a `List<String>` parameter, the words read by OCR beside each copy, never by the app's tree:
  `Do.pressFirstSaying(SignIn::codeDevices, deviceRow)`. When no row is listed, or the list is empty, the run asks its
  user to rank the rows it read (`Ask.ordered`), keeps the answer in the parameter (`Params.set`, so give it
  `@Param.Shown(changes = DURING_RUN)`) and presses its first; the next run asks nothing. Cancel ends the run.
  `edit_plan`'s `press` takes it as `firstSaying`, and `read_map` shows it.
- **`api.console.Ask` is deprecated for removal** (2026-12-18): asking is the plugin contract's
  `com.botmaker.plugin.api.ask.Ask`, which plugins extend. Studio's upgrade rewrites `text`, `number`, `whole`, `yesNo` and `choice` to
  `Ask.value(prompt, String.class)`, `double.class`, `int.class`, `boolean.class` and `Ask.one(prompt, List.of(…))`.
  In a run the new `Ask` asks through the run's host and, on a PC with a desktop, in a window of its own beside it:
  a click on a choice, clicks in order for an ordered one, a field for a plain value (`plugin.run.WindowAskDoor`, the
  toolkit's `Asks.window`). The first answer wins, from the window, Studio, a tool or the phone; the others close.
- A method reference in a screen, a goal or a need (`Custom.of`, `Pick.where`, `Need.atLeast(Progress::gold, 100)`,
  `Accounts.signedIn`) is held by Studio as the reference itself, no longer as its text (2026-12-17). It is written as
  before, and the bot's code does not change.
- A field that types a parameter is told by the assistant's tools (try_input, go_to_screen) from the bot's Java as
  written, its last call counting. The 🎯 Goals window and the map audit plan through a `Custom` input as a run does;
  no tool runs its method.
- Moving a goal to another tier of a plan (edit_plan's tier, the 🎯 Goals window) reads the plan's tiers from
  `Plans.java` as written, each goal by its name, so a plan whose goals check facts moves its goals too.
  list_goals says each goal from its parts as written; a goal written another way is listed "written by hand".
- What matches the map against the game as it shows now (🗺 Screens' live view and Explore, try_input,
  go_to_screen, the picture and marker checks) reads the screens from the bot's Java as written, each part
  evaluated alone. A part Studio cannot evaluate, such as one a method of the bot builds, is left out of the
  match, and the rest of its screen still matches. The map is read once for both the editor and the matcher.
- The map's own edits (edit_map: inputs, verdicts, ways, a way's pick, new screens, facts, groups and their parts,
  a screen's selected tab and a group's way back) look up screens, groups and inputs in the bot's Java as written,
  each part read alone. A part the map cannot read is named in the refusal rather than failing the whole edit.
  Screenshots are found, named and saved by the paths the Java writes, an area's pages included.
- What a website discovery run settled is written over the map as the bot's Java holds it: the screens it names,
  whether a link is a page's way back, a way it may not add, and the ways an input made twice still goes through.

- Adding a way into a screen (🗺 Screens' map, add_way) checks the bot's Java as written: whether the part is an
  input of its screen, whether it is the way back up, the screen it is reached through, or a way the map has
  already, a group's part included. A screen's markers, as the picture tools and the screen desk compare them before
  and after a cut, are read off the Java too.
- A way's condition and pick, taking a way off, a new screen under another, the way back (a key as the way back,
  taking it off, where it lands), a look's condition and markers, and moving or tidying the map's cards look the
  screen, its ways and its looks up in the bot's Java as written: a way whose condition is a method of the bot is
  found, and a way through a group's part is not taken for one through a field of the same name.
- The input edits — needs you, resend, gesture, typing, drag, place, a text button, a button on a parameter's line,
  a readout, a row readout and a spot — check the screen and its input in the bot's Java as written, and name a new
  field beside the fields the Java declares; a hold's or a drag's time and the gesture a button keeps are said as the
  Java writes them.
- The screen edits — rename, popup, screen of the tree, end, setup role, tab, start, panel, a new start screen or
  screen after another, a way on its own, delete and drop shot — check the bot's Java as written: a refusal names
  why the Screens class will not read instead of evaluating it, and a screen whose kind is written by hand reads as
  the Java says. Deleting a screen, or taking it off the map, removes the shots its Java names even when its map
  would not evaluate.
- `try_input`, `crop_pictures`, `not_a_screen` and `save_element` read the bot's Java as written where they look a
  screen up or answer from the map's structure: which screen a cut goes to, whether one may become a popup, which
  screen still owes its marker, what is left after a try and where Discovery goes next, and why a screen cannot be
  taken off the map.
- `read_notes`, `read_guide` and `write_notes` read the bot's Java as written: each screen's name, how far it got,
  what it owes, whether it is all cut and its notes, and the stage the bot is at with what Discovery still owes. A
  screen with a part built by a method of the bot no longer stops them.
- `read_map`'s screen and group lines read the bot's Java as written: the tree of cards, each screen's marker, back,
  ways in, groups, selected look, setup words (needs you, says, shows, resends, refuses, rests, takes, owes, forced
  update), looks, rows and what a press costs, trees and notes, and each group's screens, back, parts and notes. A
  screen with a part built by a method of the bot is listed like any other; only a part's own words (a mark's label,
  an action's line, a readout's area) are still worked out from the part alone.
- `read_map`'s checks of what the map cannot do read the bot's Java as written: a screen no way reaches, a way in
  through a way back, a trap, a popup with no way out, an input with no verdict or seen nowhere, a tree's node no
  offset places, a picture inline or with no file, two screens their markers cannot tell apart, an area's unused
  places and an app's screens told by pictures only. A screen with a part built by a method of the bot is checked
  like any other. A tree's field is named as the bot wrote it (`damageTree`).
- `read_map`'s *Next to explore* line reads the bot's Java as written. The map's graph rules (its home, the screens
  a run cannot come back from, path costs by each screen's `loads` and `takes`, the screens a fight ends on, inputs
  with no verdict, ways in through a way back, what to explore next) are now one implementation shared by a run and
  the editor.
- `read_map`'s checks of a screen mapped by the UI tree, of a picture held twice through groups, and of a goal an
  input may serve read the bot's Java as written: a screen with a part built by a method of the bot is checked like
  any other. A scrolling area whose list is found by an element is said too.
- A screen whose `back(…)` names an input the map no longer has still counts as having a way back in a run, as it
  did before 2026-12-16 and as the Screens window says; and the Screens window reads a kind written over another
  (`.popup().start()`, `.popup().notPopup()`) as a run does, the last call winning.
- `Scrolling.holding` and `TextButton.of(Caption)` are carried over by their own bodies, not by a rule of the SDK's
  (2026-12-16): an upgrade still rewrites your uses, and needs a Studio of this release or newer to do it.
- The assistant's map edits write the part they change as the bot's Java: a fact's readout names its parameter
  (`.into(Progress::gold)`), a verdict is `.free()`, `.spends(Progress::gems)` or `.never("why")`, a field types its
  parameter by method reference, a lifted part keeps the calls it was written with, and `not_a_screen` marks the
  way in `.tried()`. None of them writes a value a run built any more, which no Java says.
- Every other map edit writes only the part it changes, as the bot wrote it: a shot, a group's tab, a tree's
  offsets, a disabled look, a shaped readout, a screen's look and its way back are edited in place. An edit that
  spans a screen's fields and setup (a tree's answers, lifting a part into a group, a picture taken off the map)
  writes each field alone and, of the setup, only the calls that changed among its ways in, way back, kind, load
  time, shot, groups, selected tab, looks, and now its notes, route and examples; any other setup change is refused
  with what to change in the Java.
- The assistant's plan edits and the Goals window's order edits read the actions as the bot wrote them: an action that
  needs a fact, waits on a method of the bot or presses the first of several ways can be ordered (`.over`, ★, ⤓), named
  by a done goal and given a bot to call, where it was said to be no action, or written without its call. A circle of
  `.over`s is found through such actions too.
- The screen and input pickers show the picture a run knows the screen by: a tab's is its button's selected look, a
  button marks by the last of `.marking()`, `.absent()` and `.unmarked()`, and one shown in several looks comes after
  a mark of one picture. An input's row says `drag`, `, repeated`, the words of a button found by text, and a strip's or
  a tree's own count, where a locked strip counted its lock too.
- A run's box goes as soon as the game stops showing what it boxed, in a recorded video, in Explore and over the game.
  It stayed until the run knew the next screen, and hung over that screen for seconds. A page that only dims or greys
  keeps its boxes.
- The map's card rules (made known from, opens, tried, left, done, presence, ways back) are written once, over a map
  however it was read; the Screens window's cards and a run's walk answer by the same rules, so the two never
  disagree on one map. A popup's close button written in place counts as its way back in the window too, and a text
  field whose picture says help is tried last in the window as in a run. A run reads the map's edges once.
- A screen's line in `Screens.java` reads the bot's Java as written: it finds its screen by its setup as written, so
  two screens whose setups come out equal stay apart, and a screen reached by a way open only while a method of the
  bot (`.when(Bot::eventOn)`) shows its card where it drew the bare slot. Its way back, looks, notes and inputs come
  off the Java too, so a screen the evaluated map lacks still lists its inputs. An input's row reads the same there
  and in the Screens window, by one set of rules. A button is in a strip, a tree or an area only when that holds its
  picture: not for being the padlock a strip is locked by, nor a node another one follows.

### Added

- A run recorded with its boxes (Studio's ● Record ▾ *With the run's boxes*, `run_bot {record: boxed}`) shows what the
  run found and clicked, in the desktop overlay's colours: the SDK's run view paints each recorded picture
  (`RunView.paint`, `run.MarkPainter`), scaled from the device to the picture, each mark fading as in Explore.
- A run's boxes stay while their screen shows: a picture found, or an area read, keeps its box whole until the game
  shows another screen, then fades in half a second; found again, it stays one box with its new score. A click or a
  swipe fades in a second. In Explore, in a boxed recording and on the desktop overlay (`RunMarks`).

### Fixed

- A run starts about 10 s sooner: the start's check that the game takes a key (`GameSmoke`) ends once the key came
  back, where it waited its whole 10 s for an "isn't responding" that a game that took the key never shows.
- Telling which screen the game shows is faster: a screen's absent pictures are searched only once its own markers
  showed, where each look searched every screen's all over the frame (a fifth of a sign-in run's time).
- A press's words are read faster: a frame like the one read last is not read again, and a ranked press's
  `spentIf` watch ends once the page it led to shows without the words, where it always watched 12 s (Google's
  two-step list spent a sixth of a sign-in run there).
- A run stuck reads its plan's goals before its recovery restarts the game, and ends done when every goal is met: a
  flow that ends by leaving the game (Google's sign-in, on the home screen) is no longer restarted for nothing.
- A run's frames of an Android device come from a scrcpy stream, taken at no cost, where each `screencap` took ~200 ms
  (a fifth of a sign-in run); the screencap stays the floor when the stream does not start or dies, tried again every
  30 s, and every tool's look stays a lossless screencap, for the pictures cut from it.
- A plan's end look and its idle looks let the screen hold still (at most 2 s) before doing what it does on sight: a
  sign-in met on Google terms ended with Google services just come and unanswered.
- A walk's waits look every 250 ms from one look's start to the next, where they slept 250 ms after each look's own
  ~200 ms.
- 🔭 Explore ▸ Run shows the bot's live runs: a chip per run, naming the device it plays on and the screen it last
  reached. The newest is shown until you pick one, and a picked run stays until it ends. Its game plays live in the
  frame, with a box where it found a picture and a ring where it clicked, each fading out. Several runs at once each
  show their own device: a run tells which one it plays on once it picks it.
- The assistant's `edit_map drop_shot` takes a screen's shot off and deletes its file: one taken on another device, or
  one showing an account. The screen's markers and inputs stay, and the next walk that reaches it takes a new one.
- The assistant's `edit_pictures delete` takes a list, `pictures`, in place of one `picture`: each still in use is kept
  and said, the others go.
- The assistant's `setup reference_copies` says how many read-only copies of each reference device may run at once,
  and sets it (1 to 8), as the Reference devices tab's *Copies at once* does: each copy is one more place a run is
  dealt, so two runs at once no longer need the tab.

### Removed

- 🗺 Screens' ● Live on a screen's tab: the game live is 🔭 Explore's now. ❄ Freeze grabs one frame of the game
  when pressed, as it is now, with no live view before it, and ❄ Again grabs another. Clicks, keys and the wheel on
  the board no longer go to the game, and its *Record* of a way a click proved went with it: ▶ Try records ways.

### Fixed

- A run no longer says each tuning value in `Sdk.java` (confidence, delays, patience…) is ignored: they are read by
  their marks with the settings, and are now claimed like the VM and guard words.
- 🔭 Explore boxes what a screen map's run finds and rings where it presses: the walk matched on a frame it held and
  tapped through its source, and neither was told to the run's watchers, so the live frame showed no mark at all.
  Every kind is told now: a button the walk is about to press however it was found (a text field, a node, a copy, a
  picture in an area, every copy of a repeated one), the words a caption was found at, a secret field the door types
  into (ringed), an area read for its text or number (a dashed box, new), and a scroll or a drag (a line, new; the
  desktop overlay draws both too).
- A button whose looks score alike is told by colour: a match scores shapes, not brightness, so Google's greyed "Tap
  Yes" row scored 0.99 on the row shown normal, and a run skipped the way as greyed. Of looks within the tie, the one
  whose cut is nearest the shown pixels is taken.
- `edit_map add_marker` writes a new marker, absent or not, as its calls (`Mark.of(Pictures.ARROW).absent()`): a new
  mark fell to its evaluated object, which the host cannot write, so the tool refused "could not write".

### Changed

- Built against botmaker-shared 0.14.0 (was 0.13.0).
- Built against botmaker-session 0.12.0 (was 0.11.0).
- Built against botmaker-plugin-host 0.17.0 (was 0.16.0).
- Built against botmaker-plugin-basics 0.15.0 (was 0.14.0).
- Built against botmaker-plugin-parent 0.10.0 (was 0.9.0).
- Built against botmaker-java 0.7.0 (was 0.6.0).
- Built against botmaker-bot-api 0.3.0.

## [1.14.0] — 2026-12-14

- **Edits read a value's parts where it has no value in the editor** (2026-12-14, plan
  `2026-12-14-tools-read-expr-parts.md`): a ranked press naming the bot's own enum (`Do.pressFirst`) is pressed again
  and replaced, its ways' constants of one enum checked; an action's need on a fact is replaced by the fact as
  written (`Need.when(fact)`), the action found off its parts; `list_goals` says a goal naming facts off its parts,
  each fact by its label (`Progress › gold at_least 100`), where it said "written by hand"; tagging, untagging and
  deleting a tag find the bot's `Tags` constants by their expressions, so untagging a picture takes the tag off.
- **A cut picture is written again** (2026-12-14): since nothing records calls, a picture cut at a box
  (`.at(…)`, `.in(…)`, `.frames(…)`) wrote nothing; a cut now edits those calls of the picture as written, its path and
  tags kept, and a renamed picture has only its path rewritten.
- **A new screen or input is written with its calls** (2026-12-14): a new screen, a new input or area, was written
  from its value, which no Java writes back once it is tried, never pressed, a start screen or scrolled
  (`Button.of(Pictures.GO).tried()`, `Setup.named("Loading").start()`, `Scrolling.of(…, …).members(…)`). Each is now
  built as its factory and the calls saying the rest, so a later edit moves, scrolls or retypes it. A screen's
  `.backTo(…)` is written by the map's edits too (`lift`), and `input_when`, `look_when` and `way_when` take a bot
  method whose value Studio cannot read, written as the bot names it.

- **A pick on a desktop of several monitors lines up** (2026-12-14): one stage cannot span outputs, and on Wayland
  the compositor put the overlay at one monitor's corner, its picture shifted off what it showed. A frame across
  monitors (`EditorFrame.covered()` false) is now shown fitted on the primary screen with its picture drawn, as an
  emulator's is; a pick's numbers still count from the desktop. A Point's *Edit values…* preview draws the
  monitors and the point on them (`ScreenPicks.space()`).
- **The input picker, the screen pick and Manage Pictures' screen groups read the map as written** (2026-12-14, plan
  `2026-12-14-tools-read-expr-parts.md` phase 2a): a screen's name, shot and card picture, its inputs and their kinds,
  a strip's members and every picture a screen names come off `MapShape` (`ScreenMapRead.shape`, kept per history
  stamp), never an evaluated `MapScreen`, so a field holding a method reference, `typesParameter(Login::email)`, is
  offered and grouped like any other.

- **The editor's map read as written** (2026-12-14, plan `2026-12-14-tools-read-expr-parts.md` phase 1):
  `MapShapes.read` gives a `MapShape` off the bot's `Screens` and `Groups` expressions, nothing evaluated: each
  screen's parts by `PartKey` (its groups' too), its ways in (`from`, `after`, `fromWay`, `alsoFrom`, with their pick,
  looks and condition), its way out, `backTo`, `panelOf`, and each group's parts and way out. An input, screen or group
  an argument names is found by the host (`PluginValues.member`), so a way written `when(Bot::eventOn)` or by a lambda
  reads like any other. `ScreenExprs` reads one setup or field as written. The tools move onto it next.

- **The SDK's own checks green again** (2026-12-14, plan `2026-12-13-plugin-expressions.md` phase 12b, part 1): a
  screen's writes (`PartWrites`, `InputExprs`, `SetupExprs`) and the wait on the FX thread (`FxThread`) sit in
  `plugin.pictures`, so `pictures` no longer names `assist`; the assistant's test host answers expressions as a bot's
  host reads them (`ObjectRow` reads and writes through the SDK's grammar, `TestNames` names the bot's constants, a
  chain is seeded as the bot's Java, facts and parameters are declared and typed, constants found by the host); the
  tools' wording is shorter, within the tools' budget again; `edit_plan` and `edit_goals` find a goal among the bot's
  `Goals` constants instead of evaluating its check.

- **Editors write through `set(Object)`** (2026-12-14, plan `2026-12-13-plugin-expressions.md` phase 10): the
  contract's `write(Object)` and `source()` are gone; a screen constant nobody reads is labelled by its expression.

- **The SDK's classes are no longer woven** (2026-12-14, plan `2026-12-13-plugin-expressions.md` phase 9): a `Do`,
  `Goal` or input's links are the bot's calls, read by running them and edited as its expression. A linked value a
  run made (`Do.press(x).every(…)`) has no factory that rebuilds it, so the host refuses to write it, naming the type,
  rather than drop its links.

- **Agent text is resolved once, at the tool's edge** (2026-12-14, plan `2026-12-13-plugin-expressions.md` phase 8b
  part 2): a fact, condition, row field or parameter an edit names is found by the host (`SdkExprs.fact`,
  `SdkExprs.reference`), and what a write declared comes back from the host (`services.parameter`, `component`):
  no `::` split and no name rebuilt in `plugin/`, and the SDK no longer qualifies its own account types. `edit_goals
  keep` names the kept fact by `group` and `name`; `way_pick` refuses a parameter the bot lacks instead of adding
  one; the Goals window's fact pick holds the parameters themselves. `save_element shape` plans twice: once to know
  what to declare, then with each accessor the host finds.
- **Goals and presses keep the bot's Java** (2026-12-14, plan `2026-12-13-plugin-expressions.md` phase 8b):
  `edit_goals` writes a sign-in, a two-way test, a row test and a keep by `Expr`, the parameter, row field and facts the
  bot's own (`Need.when(Progress::x).isUnset()` by `Expr.then`); `edit_plan`'s press edits the action as written, a
  ranked press's parameter and enum constants found by the host, and its needs replace only the one on the same fact.
  `LinkEdits` is deleted: `placing`, `withLook` and `withVariant` are `MapScreen`'s.
- **Screens, groups, pictures and plans keep the bot's own Java** (2026-12-13, plan
  `2026-12-13-plugin-expressions.md` phase 8): a screen's actions, a group's members, a picture's tags and look, and
  a plan's tiers, goals and needs are edited by `Expr`, so a goal, tag or parameter the bot names stays named; a
  need's fact is the parameter itself (`Need.atLeast(Farm::gold, 5)`), a constant the host's lookup, never a label.
  Every value the editors build is checked whole in `ValueExprsTest`.
- **Elements and areas keep the bot's own Java** (2026-12-13, plan `2026-12-13-plugin-expressions.md` phase 7):
  save_element, a shape saved (its readout and its rows' button), survey_area, a part placed in an area, a tree's
  offsets measured, notes kept on a screen and the inspector's part edits rewrite only the calls that changed. An area
  surveyed again writes its box, views, grid and whether it ends; a shape saved again points its readout and its rows'
  button at the new row element (`Elements` constant when the bot has one) and writes its fields again. edit_map
  set_clue edits the element as written: its words calls give way to `containing(Texts.…)`, a factory by words becomes
  `byContaining`, `byRole` becomes `ofRole`, every other call and comment kept. A group's part is edited in its group as
  written. New elements are written from their value; nothing reads a recorded chain here any more.
- **Discovery's map tools keep the bot's own Java** (2026-12-13, plan `2026-12-13-plugin-expressions.md` phase 6):
  try_input, the marker and look cuts, the group and tree answers, shot naming, a Disabled look cut by a version check,
  edit_map's `set_input`, `add_fact` and verdicts rewrite only the calls that say what changed — an input's tried,
  leaving, never, locked, verdict, only telling and at times, a button's looks, copies and look-alikes, a readout's fact,
  a setup's ways in, way back, groups, selected tab, load time, shot and looks — each other call, constant and comment
  kept. `Input.untried()` is the object form of an input as it was cut. Removed: `ScreenEdits.setInput`, `setField`,
  `untried`, `sometimes` and `info`, and `LinkEdits.untried`, `sometimes` and `info`.
- **Strips, trees, areas, texts and markers keep the bot's own Java too** (2026-12-13, plan
  `2026-12-13-plugin-expressions.md` phase 5, part 2b): grouping buttons into a strip, a tree or an area, linking and
  placing a tree's nodes, adding or taking off a marker, a text, a readout or a spot rewrite only the fields they change,
  and in those only the calls that say it (a strip's members, a tree's nodes, a button's `.marking()`), the rest as the
  bot wrote it. Removing an input (⋯ ▸ Remove, edit_map's `remove_input`) does so too, its picture taken out of strips,
  trees and areas as before.
- **🗺's input edits keep the bot's own Java** (2026-12-13, plan `2026-12-13-plugin-expressions.md` phase 5, part 2a):
  the input inspector, a row's ⋯ menu and edit_map's reset and way-back edits change only the calls they mean
  (tried, never, locked, info, at times, when, gesture, drag, place, typing, cycling), through `InputExprs`, so the
  input's other calls, constants and comments stay. A way back made from a field, a key or taken off is one edit of
  the screen's fields and setup; ＋ Hotkey… declares `Hotkey.of(Key.X)`; a typed text names its `Texts` constant. The
  object edits `ScreenEdits.cycles`, `gestured` and `typing` are gone; `setInput`/`setField` stay for edit_map's
  set_input until phase 6.
- **An input's edits by `Expr`, on the contract's own edits** (2026-12-13, plan `2026-12-13-plugin-expressions.md`
  phase 5): `plugin.assist.InputExprs` says tried, leaving, never, locked, info, at times, when, gesture, drag, place,
  typing (a button made a text field by the factory of the same finder, and back) and cycling as calls by method
  reference; `ScreenEdits.editInput`/`removeInput` write one field so. `SetupExprs` uses the contract's `edited`,
  `removeAll` and `setOrRemove` instead of its own; `PartEdits.Refused` is gone for `Expr.Refused`. The object
  `untried`/`sometimes`/`info` live in `LinkEdits` until their callers move (phases 5–6).
- **A screen's setup is edited as the bot wrote it** (2026-12-13, plan `2026-12-13-plugin-expressions.md` phase 5,
  part 1): renaming a screen, making it a popup, tab, panel or start screen, its setup role, its wait on the user,
  its resend and end, its notes, load time, card corner and way back, its ways in (added, taken off, their pick or
  condition) and its looks' conditions now change only the calls they mean in `Setup.named(…)…`. The bot's other
  calls, constants and comments stay. A way in is kept as written when it does not change and built by its calls
  (`Way.of(Screens.HOME.ok).pick(…)`) when it does. An edit first takes out the calls the new one overrides. When
  that would make another setup (a call written in a way BotMaker cannot read), it appends the call instead, or is
  refused when it clears a value. Inputs, trees, strips and markers are still rewritten whole (part 2).
- **The 🗺 inspector and the slot editors edit what the bot wrote** (2026-12-13, plan
  `2026-12-13-plugin-expressions.md` phase 4): a tree's scroll, a button's new look, a press's pick and a hotkey's
  combo or sequence are written as calls (`Expr`), so only the call that changed is rewritten and the rest of the
  field, its constants and its comments stay as written. `ScreenBook.edit` edits one screen field by field
  (`ScreenFields`), `PartEdits.edit` one part of a screen or a group, and `SdkExprs` names a picture or a screen's
  field as the bot's constant.
- **A ranked step's way can be spent for the run** (`Do.spentIf(words)`): when the game shows these words after a way
  of `Do.pressFirst` was pressed, that way cannot be used now. It is skipped by every ranked press for the rest of the
  run, on any screen, and the next way of the order is taken. Google's two-step list offers SMS, but after too many
  codes its page says "Too many failed attempts". `edit_plan press firstOf` takes `spentIf`, kept as a `Texts`
  constant, and `read_map` names it. Put it on the step whose press the words answer, not on a step of the page that
  shows them.
- **A ranked way shown greyed is no way** (2026-12-12): a way whose button is seen in a blocking look (Google's
  "Unavailable because of too many attempts" row, mapped with `crop_pictures variantOf … state: disabled`) is passed
  over and the next one taken. When none is left, the run's debug trace says why each way was passed over: not in
  the map, shown blocked, or not seen.
- **The look tools see a non-kept bot on its own reference device** (2026-12-12): this PC's place naming a reference
  AVD of another version or renderer no longer points `screenshot`, `crop_pictures` and the rest at a device that is
  not running. `crop_pictures variantOf` that matches no input now lists the screen's buttons' pictures.

- **A ranked step can stay on its screen** (`Do.staysFor(constant)`): a way of `Do.pressFirst`'s order that is the
  screen itself. When the order ranks it above every way shown, nothing is pressed and the screen is left to its user.
  On Google's Check your phone, the tap-Yes way stays and the code ways press Try another way. A ranked step done on
  sight presses what the order chose, even an input marked never, as a plan's choice does.

- **`edit_plan press` writes a press of the first shown** (2026-12-12, plan `2026-12-11-press-first-of.md` phase 2):
  `firstOf {parameter, ways: [{constant, input}]}` writes `Do.pressFirst(Running::twoStepWays, TwoStepWay.TAP_YES,
  Screens.X.tapYes).or(…)` serving the goal; each constant is the bot's enum, stood in for by its name
  (botmaker-java's `EnumStandIns`), since the plugin cannot load the bot's class. A way's input must be the screen's,
  the ways one enum's, each named once. Pressed again without `firstOf`, the ways go. `read_map`'s screen view says
  "presses the first shown of tapYes (TAP_YES), …, in Running::twoStepWays's order".

- **No `@Link` left** (2026-12-12, plan `2026-12-11-recorded-chains.md` phase 8): every `@Link` and every
  `.with`/`.flag` declaration is gone from `api` and `plugin/types`; a shape declares its factory by `writtenAs`
  (and `.when`) only, and its links are what the woven build records, `new ImageTemplate(…)` and `new DigitSet(…)`
  included. The plugin's own edits keep a value's chain: the plan editor (`PlanEdits.marked`, `PlanTools`), screen
  edits (`ScreenEdits` traits and cycling, `InputInspector.scrolled`, `AreaTools`, `ElementSaves`, `ElementClues`,
  `ElementNames`) and Discovery's ways (`TreeAnswers`, `GroupEdits`) edit the recorded calls through
  `internal.screens.LinkEdits` (`onto`, `mappingArgs`, `through`) instead of copying a record, which would have
  kept no calls and lost every link on write; a value with no calls is still copied as before. `Locator.element()`
  builds an element by its factories and links.
- **The SDK's values are recorded chains** (2026-12-12, plan `2026-12-11-recorded-chains.md` phase 5): the build
  weaves `com.botmaker.sdk.api`, so each value keeps the calls it was built by and an edit changes only the call it
  edits, the author's comments and line breaks kept. A public method that answers its own type is written into the
  bot as called, so the editor's own helpers left `api`:
  `Scrolling.placing`/`unplacing`, `Button.withLook` and `Setup.withVariant` are `internal.screens.LinkEdits`, and
  every input's `with(Traits)` is private (untrying an input takes its links out). `Scrolling.holding` is renamed
  `members`; `holding` stays deprecated a release, with its `@Migrate` rule. Conditions, parameters, fields and
  methods held by name are botmaker-java's stand-ins, not the SDK's `Named…` holders. `@Link` and the `*Types`
  declared links stay until the declarations go (phase 8): a value built by a constructor records no calls and is
  written by them.

- **`Do.pressFirst`: the first of several ways the screen shows, in a parameter's order** (2026-12-11):
  `Do.pressFirst(Running::twoStepWays, TwoStepWay.TAP_YES, tapYes).or(TwoStepWay.SMS_CODE, smsCode)` presses, once
  on its screen, the first way the user's list ranks that the screen shows; a way the list leaves out is never pressed,
  and none shown presses nothing. For a page whose choices differ by account, such as Google's two-step list.

- **A new run tries a step an earlier run failed at once** (2026-12-11): the earlier failure holds nothing back, no
  wait for its retry, so a map fixed between two runs is tried as soon as the run gets there.

- **`Do.ifUnmet()`: a press answered when the game's goal stays unmet** (2026-12-11): `answeredBy`'s bot is called
  when, after the press, the run is back on the press's screen and a goal the action serves still says no, or at once
  when the press led out of the game (another app's page over it, no screen of the map shown); the input is then
  pressed once more. The game decides, never another app's words. `edit_plan press` writes it with `ifUnmetCalls`. Sword x Staff's Link Account opened Google's
  sign-in page instead of the toast `ifShown` watched for once Play services updated.

- **A walk no longer presses Android's Back on a screen whose Esc opens another** (2026-12-11): Back is Esc on
  Android, so on a screen whose Esc is mapped to a quit prompt the default way back is no way. Sword x Staff's walk
  pressed Back on Title, then Cancel on the quit prompt, again and again.
- **A game that hangs on every touch stops the run instead of being restarted again and again** (2026-12-11): once
  a run on an emulator has its first screen, one harmless key is sent and Android's "isn't responding" is watched
  for 10 s; with the game's main thread idle under it, the game is restarted once and asked again, and hung again
  the run stops: "<game> stops responding when touched since its update on <date>. Your setup is fine; this needs a
  fix from the game's developer." A game stuck again under "isn't responding" within two minutes of the restart that
  dialog ordered stops the run the same way. A game busy under the dialog (loading) is never called hung.
- **A device whose Google Play services is too old stops the run, saying how to update it** (2026-12-11): once a
  run, after the game starts on an emulator, the device's Play services is compared with the version the game was
  built against (its manifest, else its own "Requires N but found M" log line). Too old, the run stops: on a kept
  device, update Play services from the Play Store signed in; on a copy of a reference device, which is never signed
  in, the reference device needs a newer system image. A game hung by an old Play services is no longer restarted
  again and again.

- **A run updates its game before it starts** (2026-12-11): a bot whose `gameUpdates()` follows the latest version asks
  Google Play for the game's newest build (at most once an hour) before its first launch, and installs it first when it
  is newer, from Play's files with the map's signer; on a reference device as a new game layer, its copy stopped so
  the launch boots it. Play silent, or the update failing, the run goes on with the installed build and says so in
  one line. A pinned bot never updates.
- **A pinned game that doesn't verify stops the run** (2026-12-11): the installed game's signature is checked at its
  device's own Android version, and one that does not verify there stops a run whose map names a signer, as another
  key does.
- **The map keeps the key its game was signed by** (2026-12-11): `GameVersion.signedBy(sha256)` beside the version in
  `Sdk.mappedOn()`, written when the author cuts a picture on a reference. Every install of the bot's game (an update
  before a run, a setup layer's rebuild, `install_game`, Get an app, an app file picked by hand) takes only that key or
  one rotated from it, and a run whose installed game another key signed stops at its start and says to reinstall it
  from Google Play. A bot with no `signedBy` installs and runs as before.
- **"Isn't responding" restarts the game as it should** (2026-12-11): each dialog a run answers with Wait counts, though
  no look saw the game clear before the next one (eight in 46 s counted as one), and a restart they owe is taken at the
  walk's next look, not only between plan steps. A game whose main thread still uses the CPU under its dialog (20% of a
  core over a second; the process's other threads count for nothing) is busy, not stuck: it is waited on and counts toward no restart, until it has worked for three minutes.
- **`Do.ifShown(words).answeredBy(bot)`** (2026-12-10): a press names words the game may show just after it and the
  linked bot that answers them (`.ifShown(Texts.NO_CREDENTIALS).answeredBy(Bots.BOTMAKER_GOOGLE_SIGN_IN)`). Studio
  reads and writes both links, and `read_map` lists them on the action. A run that presses it (the plan, a walk on
  sight, `Navigate.press`) looks for the words for 4 s; seen, it calls the bot, presses once more, and keeps the press
  as not working if the words show again. Then `then`'s bot runs as before. `edit_plan press` sets it with `ifShown`
  (the words, kept as a `Texts` constant) and `ifShownCalls` (a linked bot's constant), both or neither.
- **`setup set_reference_device(version)`** (2026-12-10): the assistant sets `Sdk.referenceDevice()`, which the
  canvas leaves read-only, to a version this BotMaker builds (`android_34_v2`); a bot moved to v2 plays on v2's kept
  devices.
- **Reference device v2** (2026-12-10): `ReferenceVersion.ANDROID_34_V2`, v1 with a 128 GB data disk (64 or 32 GB on a PC short of space) the host fills
  only as Android writes, so a game's update never runs out of room. A new bot is given v2; a bot naming v1 stays there.
- **"Isn't responding" is answered while a touch waits on the game** (2026-12-10): a tap, swipe or key that the game
  has not taken after 7 s looks for Android's dialog every 2 s beside it and answers it, during a run or a try. A
  touch to a hung game held the shell every look went through, so the run saw the dialog only after giving the touch
  up, and counted it as a crash.
- **A goal keeps a fact; a fact compared with a fact** (2026-12-09): `Goal.keeps(Keep.into(Progress::boundGameId,
  Progress::gameId))` writes `gameId`'s value into `boundGameId` the first time the goal holds while it has none, and
  never writes over it. `Need.when(a).sameAs(b)` holds when both facts read the same once stripped (unknown while either
  is), `Need.when(a).isUnset()` while a fact has no value. A goal whose every action is held back by a need on facts no
  screen reads waits for its user (the run's card turns amber, with words) instead of idling silently. `edit_goals`
  takes `keep` (adding the kept fact when missing) and `fact` tests `is_unset` and `same_as`. `edit_plan needs` holds a
  screen's action back until a fact `is_set`, `is_unset` or is `same_as` another, replacing its need on that fact.
- **Never holds back only a run exploring alone** (2026-12-09, the user's call): a plan presses an action serving one of
  its goals though its input is marked never, and walks through such an input when no way goes round it; the plan is its
  user's choice. An action done on sight, or a press of the bot's own code, still never presses one. `Block.NEVER` is
  gone.
- **A press calls a bot by its constant** (2026-12-09): `Do.then` takes the bot's `CalledBot`,
  `.then(Bots.GOOGLE_CHOOSE_ACCOUNT)`, a `@Link` the editor reads and writes; the call sets nothing, so the called bot
  runs on the values the top bot keeps for it. `edit_plan press` takes `then` (a linked bot's constant, in any case) and
  reads the action back, refusing when `calls/Bots.java` lacks the constant yet. Breaks `Do.then(Call)`.
- **Words that are a parameter's value** (2026-12-09): `Caption.saying(GoogleAccount::login, area)` reads the area
  and matches the line showing the run's value of the parameter, so `Button.of(caption)` presses the row of a list
  that names the dealt account, with no picture of the row and no app tree. With no value dealt nothing is pressed.
  Such words tell no screen: `Mark.of` refuses them.
- **A called bot plays where its caller plays** (2026-12-09): the place pool is `lentToCalls()`, so a bot a run calls
  is dealt the caller's place, never its own reference device.
- **The sample bot's called bot names its version** (2026-12-09): `CalledBot.from("g:a:v")`, the form bot-api's
  called-bot copies take.
- **A screen with no input of its own can finish Discovery** (2026-12-09): a band the next screen follows on its own
  (a "Logging in…" over the title), once `write_notes allCut`, and a tab whose only inputs are its group's, no longer
  owe "no input cut yet" for ever.
- **A learned shade with a wrong meaning can be forgotten** (2026-12-09): `edit_map forget_shade state` takes every
  learned shade meaning that state out of the bot's shades, so a bright look kept as a blocking state (and refused by
  every walk) is a version of its button again. 🗺's screen panel now lists the kept shades the game shows, each with
  ✕, beside the hover, press and relit ones it listed already.
- **The assistant's tools see a relit screen by the picture model** (2026-12-09): the mapping tools' walks and looks
  now hand the bot's shades over as a run does, each relit screen read in the map, so a relit screen's pictures and an
  island's views are recognised by
  the model in the tools too; before, a walk to Home's storage chest by day knew no view and never moved the camera.
  A process that loaded another ONNX Runtime before its plugin was reloaded (the core, after an SDK upgrade) no longer
  remembers that refusal for seven days: it says to restart, and the next process runs the GPU.

- **The picture model on the GPU** (2026-12-09, the user's call): on a machine with a GPU of any vendor (AMD, NVIDIA,
  Intel, Apple), DINOv2-small runs in fp32 on ONNX Runtime's WebGPU provider: 40 ms a whole frame and 6 ms a picture on
  this PC's RTX 3050, against 215 and 14 on its CPU. The WebGPU library comes from Microsoft's `onnxruntime-webgpu`
  wheel (about 25 MB, Linux x64, Windows x64, macOS arm64) and the fp32 model (88 MB) from the same Hugging Face
  revision, both pinned by size and sha256 and fetched with the int8 model; nothing to install. A machine without a GPU,
  or where the library or its session fails (remembered), runs the int8 model on the CPU as before. ONNX Runtime goes
  from 1.32.0 back to 1.27.0, the wheel's newest, since both must be one version.

- **A picture recogniser in the SDK** (2026-12-08, spec `2026-12-08-relit-shade-design.md`): DINOv2-small, run by ONNX
  Runtime (a new dependency, 56 MB with its natives for Linux, macOS arm64 and Windows), gives an image's vector and its
  patch vectors, which still agree where the game re-lights a screen. Nothing uses it yet; the relit shade comes next.
  OpenCV 4.9's DNN could not run the model.
- **Pictures and views found by DINOv2 patches** (2026-12-09): the recogniser finds a picture on a re-lit frame by
  its patch vectors, confirmed by the picture's own vector, the copy nearest where the picture sits winning a tie, and
  picks an area's view with a shift allowance only when it leads the next. Calibrated on a whole day and night of
  Home; not yet used by a run.
- **The picture model kept in the user's cache** (2026-12-09): DINOv2-small int8 is pinned by size and sha256 and
  fetched into `<cache>/models/dinov2-small/<revision>/`, one download at a time, a bad one deleted; never in a bot.
  A run without it says so once and goes on with colour alone.
- **🗺 lists relit shades** (2026-12-09): *How buttons answer* shows each as `relit on Home, Character`, with ✕ to
  forget it; a run then finds those screens' pictures by colour only. `docs/architecture/screens.md` says where the
  model runs, its pin and cache folder, and the calibrated scores.
- **A run reads a relit screen by the picture model first** (2026-12-09): a run's every look (`find`, `findEach`, a
  walk's markers near their places, `findWithin`, `mayShowEach`) finds a picture of a screen a relit shade names
  (Home) by the model first, day or night, colour only where it misses; a picture with a place
  is looked for in a window around it (its place grown by 60 px or its own size), one place of the slide and its own
  place confirmed: 96 ms a picture on this PC's CPU over 45 night frames, where the whole frame's pass took 1.5 s and
  each picture 0.18 s more. Only a picture with no place pays for the whole frame. Every other screen stays colour's,
  and the model never runs for it. A picture's own vector is read at 112 px, not 224: 62 ms a picture, all 225 night
  finds still right, the right and wrong scores still 0.14 either side of the threshold.
- **A relit screen is mapped by the picture model** (2026-12-09): the assistant's tools (`survey_area`, `find_picture`,
  a cut placed in its view, every look of `ToolReach`) find a picture of a screen a relit shade names (Home) by the
  model first, colour only where it misses; every other screen stays colour's, and the model never runs for it.
  `survey_area` looks in each view at its place on a frame of the shot's size, so a picture is sized as on the game,
  and runs the model once a view for every part it places.
- **An area surveyed again keeps its box and starts at its start** (2026-12-09): `survey_area` keeps the box the area
  has, rather than measuring it anew from what moved (at night Home's top bar and chat changed too, and the box became
  the whole frame); a list left part way along is scrolled back to its start before its views are taken; and a part the
  area places already is looked for again and placed where a view shows it now, so a place from a survey numbered
  otherwise does not stick (one no view shows keeps its place). A tool's look near a picture's place takes the model's
  hit only near that place, as colour's.
- **An area's views step by the arrow keys, and switch at once** (2026-12-09): on 🗺's board, once an area surveyed
  as views or its strip is clicked, the arrow keys step through its views (a grid by rows and columns, one line
  either way, `AreaScroll.step`). Each view's picture is read once per drawing and the last one stays shown until the
  next is read; before, every click read it again, and the shot under the box showed meanwhile. The keys hold past a
  click on the card (whose press gives focus to the board's scroller, so the area takes it on the release) and past the
  board's own redraws (`ScreenCanvas` keeps which area had them); an arrow with Shift, Ctrl or Alt is left alone, and
  up or down in a ragged grid keeps the column.
- **A bot's older shades read again** (2026-12-09): a button's shade written `new Shade(…)` with seven arguments, as
  every bot wrote one before relit shades, is a shape of its own, so `shades()` stays editable and `learn_shade`
  writes into it instead of answering that the project has no shades value.
- **which_screen proposes a relit shade** (2026-12-09): on a screen whose markers show, when the picture model finds
  two or more of its pictures colour missed near their place, it says `edit_map learn_shade fit relit-<screen>`, which
  writes `Shade.relit(Screens.HOME)` (or adds the screen to the bot's relit shade) and starts the model's download. No
  state is asked. The first look waits up to 60 s for the model, else says it is downloading.
- **A relit shade finds a re-lit screen's pictures by DINOv2** (2026-12-09): `Shade.relit(Screens.HOME)` in
  `Sdk.shades()` names the screens the game re-lights (Home's night). On them, a picture, a button or a marker colour
  misses is looked for by the picture model, near where it sits, with one run of the model per frame however many
  are looked for; an area's view colour cannot tell is picked by it too; and when no screen shows by colour, the
  relit screens' markers are looked for that way last. Colour stays first, a screen no relit shade names never runs
  the model, and each search is one `relit <picture> <score> <ms> ms` trace line. A bot with a relit shade waits in
  its Run window while the model is fetched, and starts on colour alone, said so, when the download failed.
- **Surveying Home's island takes its views** (2026-12-08): a survey of a game's parallax area took one view and
  stopped. A jump is now half the box, dragged slowly and centred on it, so it neither ends off the screen nor flings
  the camera on; a jump counts as moved when most of the box changed, even where the fixed HUD hides the shift; and
  the survey places the screen's buttons its shot does not show, found on a view (Home's chest and package card).
- **🗺's board shows an area's views** (2026-12-08, spec `2026-12-08-area-views-design.md`, layout B): an area
  surveyed as views shows one view over its box on the shot, its parts boxed on it, and a strip of every view's
  thumbnail under the shot (a grid for a two-way area), the shown one outlined and a dot on each view holding parts. A
  thumbnail clicked shows its view, and picking a part shows the view it is in; the view shown stays through a redraw.
  An area that scrolls across or both ways is drawn too.
- **The walk jumps view to view** (2026-12-08, spec `2026-12-08-area-views-design.md`): a button placed in a view of
  an area surveyed as views is reached by `AreaViews`, which jumps as the survey did (three quarters of the box, column
  first, then row; the wheel by its notches) and after each jump recognises the view it landed on by the box's crop
  (`VIEW_SCORE` 0.7). A fling that went two views, or a jump short, is caught there; nothing recognised (a popup over
  the area) gives up with the frame as it was, and twice as many jumps as views end the walk. A stitched area is
  walked as before.
- **survey_area takes an area as views** (2026-12-08, spec `2026-12-08-area-views-design.md`): an area is no longer
  stitched into one content, which a game whose layers scroll at different speeds (Home's island) cannot give. The
  survey finds the box by one scroll, then jumps three quarters of the box at a time (a drag; the wheel keeps its
  notches) to the end, a two-way area in rows, and keeps each view's crop of the box by its column and row. survey_area
  saves them under `screens/<SCREEN>@<field>/<column>-<row>.png`, writes `.views(folder).columns(c).rows(r)`, places
  each member it held in the view where it shows nearest the middle, and lists each view's text and parts. A cut saved
  inside an area of views is placed in its view the same way. `Stitch` is gone; read_map says `views c x r`.
- **An area names its views; a place names its view** (2026-12-08, spec `2026-12-08-area-views-design.md`):
  `Scrolling.views(folder).columns(n).rows(n)` for an area surveyed as still views one jump apart, each
  `<folder>/<column>-<row>.png` (`viewFile`), and `Inside….column(c).row(r)` for a part placed in one of them, its
  numbers within that view's box. A stitched area and its places read as before.
- **survey_area stops at an animated area's end** (2026-12-08): a list's scroll counts as moved only when its content
  shifted along its axis, not when anything in its box changed, so a box that never holds still (Home's island, its
  clouds and characters) shows its end and is scrolled back; it was dragged its most scrolls each way, waiting each
  scroll's whole settle (323 s on Home, 61 s now).
- **🗺 a way back goes back where you came from** (2026-12-08): a click on a screen's way back (Resource download's
  claim) lands on the screen shown before it when that screen opens it, a group's part counting every screen showing
  the group (`ScreenGraph.openedOn`); it went to the first such screen, Stage, even when Home opened it. A screen's
  `backTo` still wins.
- **🗺 a group's part clicks like the screen's own** (2026-12-08, plan `2026-12-08-board-parts.md`): a click on a
  group's box (the nav bar's home, a back button) goes where a walk pressing it lands, the screen it opens or the
  one it closes back to; a right-click picks it, and it stays picked on every other screen showing it. Its panel
  says whose part it is and on which screens.
- **🗺 boxes that read right** (2026-12-08, plan `2026-12-08-board-parts.md`): a spot is a dashed circle at its
  press point, at least 8 px across, still tied to its ⚓. A marker on a screen's shot is a white and black double
  line, a colour no layer uses (the live board's markers keep theirs). A marker whose picture an input is boxed on
  at the same place is drawn once, as the input, whose tooltip says it is also the marker; unticking that input's
  layer in the legend shows the marker alone.
- **🗺 one inspector edits a group's part** (2026-12-08, plan `2026-12-08-board-parts.md`): a picked group part
  shows what it does, how it is pressed and its looks, and each change is written to the group, for every screen
  showing it, in one step ↶ undoes. A group written by hand is shown read-only, with the reason. Typing, drag,
  copies, place and ▶ Try stay on a screen's own inputs.
- **🗺 says what each box is** (2026-12-08, plan `2026-12-08-board-legend.md`): a screen's shot boxes its groups'
  parts too, each group in a colour of its own, and its custom data (a spot, a readout) dashed with a line to the ⚓
  picture it hangs on; a legend on the board's bar names each layer and hides it when unticked. The live board boxes
  group parts in their group's colour, and a click in one is not recorded as the screen's own input.
- **set_verdict judges a group's part** (2026-12-08): an input named on a screen that shows a group (`nav_home`,
  `BACK.close`'s picture or field) is judged once, on the group, for every screen showing it; it was refused as no
  input of the screen, while `read_map` asked for its verdict.
- **A way back is no way in** (2026-12-08, plan `2026-12-08-group-back-ways.md` phase 2): a screen whose `from`
  names a back button, its own screen's or a group's, gets no edge from it, and `read_map` says so ("say back_to X
  on the screen it closes"). `edit_map lift` turns such a way into `backTo` on the screen closed, promoting the
  screen's next way in, and refuses when it was the only one. New `edit_map` actions: `back_to` (set or clear where a
  screen's way back lands) and `delete_group` (refused while a screen shows the group; the ways in through its
  parts, which leave from no screen, go with it, and a screen left with no way in is named).
- **A screen's way back may land somewhere other than its opener** (2026-12-08, plan `2026-12-08-group-back-ways.md`
  phase 1): `Setup.backTo(Screen)`, said on the screen closed: Stage, closed by the shared back button,
  `.backTo(Screens.HOME)`. Unset, the way back lands on the screen that opened it, as before. Walks and `read_map`
  ("back … → Home") follow it.
- **A state-keeping bot is seen on its kept device** (2026-12-08, plan `2026-12-08-kept-devices.md` phase 7): when
  `Sdk.keepsState()` is true, Studio's views and the assistant's look tools (`describe`, `which_screen`, `click`, …)
  read the bot's first kept device, where its runs play and its saves are, not the reference, whose game starts
  afresh. A place naming one of its kept devices is kept. Setup's new `set_keeps_state` sets `Sdk.keepsState()`;
  `Sdk.java` refuses a direct edit, so the assistant had no way to turn it on.
- **Kept devices in the Reference devices tab and the setup tool** (2026-12-08, spec
  `2026-12-08-kept-devices-design.md` § Studio, § MCP): each reference card lists its kept devices under **Kept
  devices (N)**, a row each with its name, the Google account its book accounts sign in with (masked, `b•••@gmail.com`),
  the games they play, its disk use (up to, reflinked blocks counted whole) and its state (Free, Running, Needs upgrade
  to vX), and **Delete…**, refused while it runs, whose confirm names the saves and account lost. Which run is on a
  running one is not said: the live runs answer that only to a hold, which would keep a starting run off it. **New
  kept device** makes one in the background, refused while the reference is not built, a copy of it runs or one is
  being made already; Rebuild and Set the game up wait while one is. A device made of the reference the open bot plays
  on, when the bot keeps its state on the device, adds the bot's guest account to the account book
  (`SwordXStaff on kept 1 (android-34 v1 fast)`, named after the bot's folder, playing there). The setup tool gains
  `kept_devices` and `new_kept_device(reference)`; only the user deletes one.
- **A game that keeps its progress on the device plays on a kept device** (2026-12-08, spec
  `2026-12-08-kept-devices-design.md`): `@SdkValue(KEEPS_STATE)`, a `boolean keepsState()` of `Sdk.java`, false by
  default. A bot that keeps state and names a reference device is dealt only the kept devices it can be upgraded from
  (same recipe and renderer, no newer version, same system image), each with the account that plays there or none,
  and is refused on any other place with a sentence naming the Reference devices tab, which the Runs window also
  offers. Before its game starts, and again on a restart, a run on a kept device boots it, waits for its drift repair
  and upgrades it in place to the version the bot names; a refused upgrade stops the run, saying why.
  `KeptAccounts.guestFor` builds the guest account (`Sword x Staff on kept 1 (android-34 v1 fast)`) a kept device made for such a bot is to
  get when made.
- **A walk gives a loading screen its whole load** (2026-12-08): a walk's deadline counted only the loads on the
  way it planned, and it cut every later wait. Sword x Staff's Consent confirm is planned straight to Title, the game
  shows Startup loading (up to 600 s) first, and the walk called it stuck after 75 s. Every walk's deadline now counts
  the longest load of any screen another follows on its own.
- **A walk no longer spins on a map whose screens lead back to each other** (2026-12-08): asking whether one
  screen stands above another climbed each screen's parent until it met one of the two. Screens whose parents lead
  back to each other (two tabs of a bar, each opened by its own) made that climb endless, and the setup walk burned
  a core for minutes on a popup it should have closed. Each screen is now climbed once.
- **A loading screen that comes back is waited for again, not stuck** (2026-12-07): a screen showing meanwhile ends
  the wait on a way on its own; when the game is back on the loading screen before its time ran out (Sword x Staff's
  Consent after its download, then its restart), the walk waits again instead of saying "did not show in 600 s" after
  80 s.
- **🗺 Screens' cards stay sharp when zoomed in** (2026-12-07, the user's call): a card reads its shot at twice its
  width; once a zoom or a pan rests, each card on screen is read again at the size it draws, doubling up to the whole
  frame (1080 × 1920 for a phone), and cards out of view go back to their small copy, so memory stays bounded.
- **The reference device draws on the graphics card by default** (2026-12-07, the user's call): `Sdk.renderer()`
  starts `Renderer.FAST`; a bot that names `EXACT` keeps it. `setup set_renderer fast|exact` changes it, as
  Sdk.java is read-only on the canvas; each renderer is an AVD of its own, built from the Emulators window's
  Reference devices tab. `read_map` names a way through a group's part by the group (`by Nav bar's portal`).
  The setup layer an install walks, and the stale-layer watch, now boot the AVD of the bot's renderer; they took
  the software one, so a FAST bot's setup was kept on the EXACT AVD. A try of the bot (`Bot.trial`: ▶ Try, the setup
  walk) answers Android's own dialogs as a supervised run does: a fresh boot's "System UI isn't responding" over the
  game's consent stopped the setup walk. `edit_map add_way` with an input takes `seconds` too: how long the screen
  the press lands on may take to draw, the from screen's load time; a way the map has already only gets its time.
- **A screen's group parts are keyed by type, not by text** (2026-12-07): a part a screen shows through a group is
  the group's own part (`PartKey.OfGroup`, printed `NAV_BAR.home`), never a field of the screen spelt
  `"NAV_BAR.home"`. A way, a back or a selected tab through it writes `Groups.NAV_BAR.home`, the group's reference,
  whichever screen it was made from; `Navigate.press(Groups.NAV_BAR.home)` presses it on the screen shown when that
  screen has the group, else on the first that does. A lift declares the group's part before it moves any
  reference to it, so the screens' ways through it are kept. Exploring tries a group's inputs as the group's, not
  once per screen showing it.
- **Groups: parts many screens show, declared once** (2026-12-07, spec `2026-12-07-screen-groups-design.md`): a
  class extending `Group` nested in the bot's `Groups.java` beside `Screens.java`, with one constant
  (`Groups.NAV_BAR`), holds a nav bar's buttons, a frame's
  close or a dialog's answers, and `GroupSetup.named("Nav bar").back(…).notes(…)` says the rest. A screen shows it
  by `Setup.has(List.of(NAV_BAR))` and may name the tab selected on it, `.selected(NAV_BAR.home)`; it then holds the
  group's parts too, under `NAV_BAR.home`. A map without groups reads as before. A way through a group's input
  (`.from(NAV_BAR.character)`) leaves from every screen with the group, but the screen it opens, one whose selected
  tab it is, and a popup without the group; a screen with no `back` of its own takes its first group's. A group's
  parts tell no screen: its selected tab's Selected look does, and the group's other Selected looks are away there,
  so Home and Character tell apart by the bar alone. which_screen names a group's picture the group's, never a twin
  on a screen with it, and the map report names a screen field of its group's picture, or one picture in two
  groups: one of the two goes. The editor reads `Groups.java` as its own set (`@SdkValue(GROUPS)`), so the 🗺
  Screens window, the screen pickers and every assistant tool see each screen with its groups' parts, as a run does;
  `read_map` says on each screen line `has Nav bar [NAV_BAR], selected home` and lists each group once, with its
  parts, the screens that show it and its back. `edit_map` makes and fills groups: `new_group` adds a class to
  `Groups.java`; `lift` takes a picture off every screen showing it as a field of its own into the group, gives each
  of them the group, and points every way, way back, selected tab and look at the group's field, refused with nothing
  written while code outside `Screens.java` names one of those fields; `has_group` and `drop_group` give a screen a
  group or take it off; `selected` names a screen's tab; `group_back` gives a group its way back. Writing a grouped
  screen writes only its own fields, and a marker edit on it names its selected tab rather than each look of the bar.
- **The assistant tool budget is proportional** (2026-12-07, the user's call): `SdkToolBudgetTest` holds the guide
  under 3,500 characters and the tools under 1,350 each on average, so a new tool brings its own share and only
  wording grown past it fails; the single ceiling was raised by hand eleven times.
- **Mapping Sword x Staff's tutorial on the reference copy** (2026-12-07) found five ways the map tools named or kept
  the wrong thing:
  - *A picture a screen never shows is away only when it scores well under the bar*: Home's nav, half covered by
    Android's own nav bar, scored 0.76 and the house view it is never shown on was named in its place. An absent
    marker now counts while it scores within 0.15 of the run's confidence (`Reach.mayShowEach`).
  - *A popup opened over another is the one shown*: a reply bar over the dialogue it answers showed both popups'
    markers, and which_screen and a walk's popup closing took the dialogue, the first in the map's order. The one a
    way leads to from the other shown now wins (`ScreenWalk`).
  - *A text field tried by its picture is that field*: try_input on a `TextField` matched no input, so it recorded a
    second, plain button beside it and only clicked. It now types the field's text.
  - *A marker change is refused only for a clash it adds*: a popup's new marker that shows on another screen's shot
    the old marker showed on too (a shot kept with the popup over it) is no longer put back (`MapAudit.newClash`).
  - *A button told apart by `unlike` is no twin*: which_screen kept flagging another screen's button as a twin after
    `set_input unlike` named a picture of the screen shown; nor is a button of the screen a panel shown is a panel
    of, or of the popup that opened the popup shown, both showing under it (a dialogue under its choice).
- **A walk waits for a game still drawing after a press** (2026-12-07): a step whose screen did not show in its time,
  followed by a look showing nothing of the map, is waited for up to the time the screen it left loads in (60 s by
  default) before anything is pressed to uncover it; Sword x Staff stays black for 20 s after its Consent on the
  reference device's software renderer, and the walk said "no screen of the bot's map" at once. A way the game
  takes on its own (a download) stops being waited for when another screen of the map shows: Sword x Staff's restart
  onto Consent waited out its 600 s.
- **`Emulator.startApp` starts the app by its launcher activity** (2026-12-07): shared's `AdbDevice.startApp`, monkey
  only when nothing resolves, since monkey turns auto-rotate back on.
- **The setup walk goes to the ready screen by the map** (2026-12-07, plan `2026-12-07-game-setup-layer.md` phase 6):
  no action serves `SetupGoal.READY`, so a walk that opened elsewhere (Sword x Staff's Consent) stopped at once; once
  the author's goals leave nothing else, `SetupRun` walks the map to the ready screen (up to three times) and asks the
  plan again. `Sdk.setupPlan()` is claimed, so a run no longer says it is ignored.
- **Rebuilding a setup layer finds an ARM game's file** (2026-12-07, plan `2026-12-07-game-setup-layer.md` phase 6):
  `SetupLayers.rebuild` picks the app file by the processors the reference device lists, not the PC's alone, so an
  arm64-only game (Sword x Staff) the image runs translated installs; no file of the layer's version at all still
  boots nothing.
- **A stale setup layer is rebuilt on its own** (2026-12-07, plan `2026-12-07-game-setup-layer.md` phase 5): a run
  on a reference copy marks its game layer stale when the bot that set it up reaches a screen marked
  `Setup.setupOnly()` or runs a changed setup (`internal.emulator.LayerWatch`); a run of another bot whose setup
  differs is warned, "The game was set up by <bot>; this bot's setup differs, pictures may fail". While a project is
  open, the plugin looks once a minute and walks a stale layer of its game again once no copy of the device runs and
  no run of the bot goes (`plugin.emulator.StaleRebuilds`); a layer whose last walk failed waits for a changed setup.

- **The setup walk** (2026-12-07, plan `2026-12-07-game-setup-layer.md` phase 4): a game layer on the reference
  device is saved set up. The SDK's *Set up the game* run (`api.bot.SetupWalk`, off the bar) plays the author's setup
  plan and then the ready screen on the bare reference, for 20 minutes at most. Every goal that applies must be met.
  A typed parameter or a bot call fails the walk, because a setup never signs in. The run's last line carries the
  verdict, the setup's fingerprint and the bot. `plugin.emulator.SetupLayers` installs the game's app at the layer's
  version, walks, then force-stops the game and saves the layer with its record. A walk that ends short saves
  nothing and notes why on the kept layer. `install_game` sets the game up after an install when the map marks a
  ready screen. Setup's new `rebuild_setup_layer` action and the Reference devices tab's *Set the game up again* do
  it on demand.
- **The setup's fingerprint** (2026-12-07, plan `2026-12-07-game-setup-layer.md` phase 2):
  `internal.plan.SetupFingerprint` hashes, into 16 hex digits of a SHA-256, the setup plan's tiers as goal names
  with each goal's data parts (`.within`, `.since`, a `.when`) and the screens the map marks ready or setup-only,
  each by name, kind and marker pictures. A goal's check or a `Do`'s Java changes nothing, nor does any other
  screen. Nothing uses it yet: the setup walk records it on the layer it saves.
- **The game's setup is a plan, and the map marks where it ends** (2026-12-07, spec
  `2026-12-07-game-setup-layer-design.md`): `Setup.ready()` marks the screen where the game is ready to play, and
  `Setup.setupOnly()` each screen only a fresh install shows (edit_map's `set_setup`). `Sdk.setupPlan()`
  (`@SdkValue(SETUP_PLAN)`) holds what else sets the game up (graphics, sound, a tutorial skipped), empty at first;
  the setup walk that runs it on the reference device, and always ends on `SetupGoal.READY`, comes next. **Breaking:** `Run.home`, `Run.setup`, the `doSetup` parameter
  (`DO_SETUP`) and the assistant's `set_run_method` are gone, with no migration: a run walks the map home, and the
  upgrade resets an `Sdk.run()` that still names them. The assistant's Setup stage now asks for a map, not a home
  method.

- **A wait the user answered at once holds nothing off** (2026-12-07): a walk stopped by a screen only the user
  answers leaves its action a choice even when the game shows another screen by the time the run looks again, told by
  the walk's own outcome; a phone prompt approved within the second held Google terms off for 5 minutes, and the run
  went for another action instead.
- **Back that opens another screen is no way back** (2026-12-07): with no close button, a screen whose Escape (Android's
  Back) the map says always opens another page (not a popup, not only at times) has no default way back to the one it
  opened from; a walk took Back on Google services, landed on Account added, and went round between the two.
- **A met plan finishes its screen first** (2026-12-07): before it ends, a run whose goals are all met looks once more
  and does what the screen it stands on does on sight, as an idle look does, planning again after each look that did
  something, at most 5 times; it ended at once, leaving such a page half answered (Google services after a sign-in).
- **A run tries every action afresh** (2026-12-07): the fails an earlier run counted no longer give an action up in the
  next one, so an action with no cadence that failed past its `Again` (on a map since fixed) is tried again; within a
  run the count works as before, and the stored count, which Studio shows, is kept until the action is done again.
- **A press that leaves goes anywhere mapped** (2026-12-07): an input marked leaving (`did: leaves`), with no way of
  its own, that lands on a screen of the map, the screen the game opens on included, did what the map says; it was taken as having left the
  map, and its action as not working (GoogleSignOut's Remove account confirm landing on Accounts).
- **A run that starts on a screen only you answer waits there** (2026-12-07): a walk home stopped by a `needsYou`
  screen (a prompt sent to your phone) leaves the game on it for the plan's wait, rather than restarting the game and
  signing in again.
- **A wait on the user asks again by itself** (2026-12-06): `Setup.resends(Resend.of(input, after, times))` has a run
  waiting on a `needsYou` screen press that screen's own input once it has shown `after` unanswered, then each `after`
  again, at most `times` on one arrival, saying so each press; a new arrival counts afresh. Google's "Resend it" when
  the phone prompt never came. The assistant sets it with `edit_map set_needs_you`'s `resend` (an input field;
  `seconds`, 45 if none; `times`, 1 if none; blank clears), and `read_map` shows it. An input marked never is refused,
  since a never input is not pressed.
- **A stuck walk's hold ends on a new screen** (2026-12-06): a plan's action whose walk got stuck is left be until the
  run stands on a screen it had not stood on before, at most 5 min as before. A game still loading when the run
  starts no longer keeps the run off its first choice: Google's sign-in on a copy still booting held `agreeFirst` off,
  and the run went back to the password from Two step choice instead of on to the phone prompt.
- **The walk tools pin their place as a value** (2026-12-06): `go_to_screen` and `try_input` hand the core the place
  they look at as `Pin.of(place pool, Place.android(name))`, which the core writes; the SDK no longer writes the pin
  as Java text.
- **A run types each secret once** (2026-12-06): a run that comes back to a field typing a secret it already typed has
  gone round its sign-in, so it ends, failed, saying so, instead of signing in again. A recovering GoogleSignIn run had
  signed one account in seven times, each sending a prompt to the user's phone. A secret the door refused is not
  counted as typed; each run and each ▶ Try starts with none typed. A flow that must type one secret twice in a run
  cannot, for now. *Walk to screen* says why it ended in its last line.
- **The assistant's walks type a parameter through a run** (2026-12-06, plan `2026-12-06-tool-walks-and-rests.md`
  phase 4): a new run, *Walk to screen* (off the toolbar), walks the game to one screen as a run of the bot does, with
  its dealt values and its secret door. When `go_to_screen`'s way, or the one field `try_input` is given, goes
  through a field typing a parameter (a login, a password), the tool starts that run on the instance it looks at,
  plus its new `pins` (`pool=value`, such as the account), waits up to 3 minutes and answers with the walk's words.
  Such a field is no longer "not found": the walk says "Sign in's email types Login::email, which only a run of the
  bot is dealt."
- **An end screen can rest the run's account** (2026-12-06, plan `2026-12-06-tool-walks-and-rests.md` phase 3):
  `Setup.refuses(Refusal.REFUSED).rests(Duration.ofHours(3))` ends the run there and rests what the bot's first
  parameter of a `Key.Identity` type was dealt, so no run on this computer is dealt that account until then (Google's
  "Too many attempts"). `read_map` says "ends the run and rests its account 3 h"; the assistant sets both with
  `edit_map set_end(screen, refusal, hours)`, no refusal clearing them.
- **Several runs at once on one reference device** (2026-12-06, plan `2026-12-06-reference-copies.md`): the
  Emulators window's *Reference devices* tab sets *Copies at once* (1 to 8, kept in `HostReferencePc.copies`), and
  the place pool offers each copy as a place of its own (`BotMaker_android-34_v1`, `BotMaker_android-34_v1 (2)`, …),
  each dealt to one run and booted read-only on its own port.
- **The assistant's guide says to map an Android game on its reference device** (2026-12-06): `read_guide`'s Setup
  stage says that `set_launch_target` names the newest reference device, that every capture and run boots a copy of
  it, that the renderer stays `EXACT` unless a 3D game is too slow, and that the game's version is written as
  pictures are cut.
- **A run can be dealt a reference device** (2026-12-06): the place pool listed only the Emulators window's instances,
  so an Android bot's runs were never dealt a reference device, the one place its map holds. The device the bot names,
  once built on this PC, is now dealt before every other instance; a bot naming none may be dealt any built reference
  not retired, after its instances. An account linked to a reference device no longer reads as gone.
- **A run's log keeps no typed address** (2026-12-06): the emulator's "text" line wrote what was typed, an account's
  email included; a word holding an `@` is now logged as `•••@•••`.
- **The assistant types into a field placed beside another** (2026-12-06): `try_input` on a text field placed beside
  an anchor clicked the anchor and refused the secret. It now presses the field's own button, which carries its
  typing, and a field never learns a pressed look.
- **A look that loses its last marker is dropped** (2026-12-06): removing a picture that was a look's only marker left
  an empty look in the map.
- **This PC's reference settings are kept** (2026-12-06): *Apply* in *On this PC* said "BotMaker could not open its
  values of this PC", since their type was never declared to the host, which wrote their first value but could not
  open it again. A test now checks that every value of this PC of the SDK's own types is declared. Typing a number into
  memory or cores now counts at once, without Enter.
- **A sign-in no longer logs an account's address** (2026-12-06): the line "typing …" and the sign-in's refusals name
  a secret with the address before its `@` masked (`google:•••@example.com`, `SignInClient.shown`), as do a run's
  typing refusals, the assistant's typing answers and the credential store's failure.

- **The Emulators window opens on its Reference devices tab** (2026-12-06), in place of the Emulators tab. Each
  version and renderer has a card: whether it is built, its emulator build, its game layers, the copies running,
  whether the open bot plays on it, a rebuild that waits for its copies to stop, and *Rebuild…*. Beside the cards,
  *On this PC* sets memory, cores, window scale and sound for every reference device. A memory or cores change says
  what it rebuilds; *Apply* keeps it and rebuilds at once each device that no copy runs, and *Undo* puts the kept
  values back. The other emulators, for bots naming no reference device, are folded at the bottom. Their
  *Configure…* opens the configuration grid in a window of its own. The Configurations tab is gone, and Find types
  only into the Instances tab's filter.
- **This PC's settings for the reference devices are kept** (2026-12-06): one of the SDK's values of this PC
  (`ReferencePc.VALUE`, in `Runs.java`) holds the memory, cores, window scale and sound every reference device boots
  with. `HostConfig.referencePc` reads them, and `changeReferencePc` keeps them once they fit this PC, as one undo
  step. The host's boots read them as soon as a project is open, and a run's boots read them when it starts. The
  Emulators window has no controls for them yet (phase 11b of the plan).
- **Explore map can try the map on another reference version** (2026-12-06): its arguments take `tryOn`, a
  `ReferenceVersion`, and the walk then plays on that version in place of the one the bot names (the game installed
  and the pictures matched there), saying so first; the screens it lists as no longer matching are the ones to recut
  before the bot switches `Sdk.referenceDevice()`. `tryOn` refuses `NONE` and `UNKNOWN`. Studio has no button for it
  yet: the assistant or the shell starts it. An Android launch target now seeds the newest reference version offered
  (`ReferenceDevices.newest()`, never a deprecated one) rather than naming v1.
- **Game versions** (2026-12-06), Android games only. `@SdkValue(MAPPED_ON)`, a `List<GameVersion>` method in
  `Sdk.java`, holds the version of each game the map was made on (`GameVersion.of(package, versionCode, versionName)`);
  BotMaker writes it as pictures are cut on a reference device. The author may widen one to a range,
  `.upTo(43).upToName("1.4.3")`. A run whose game is outside the version, or the range, warns "the map was made on
  v1.4.1, the game is v1.4.2: screens may differ" once its game is up, and goes on; each screen it then cannot reach,
  or whose press it cannot prove, is warned once, and the Reports tab lists them in *Screens the game's update moved*.
  A run that meets its plan on a newer game with no screen warned says "the map held on v1.4.2: add it to the range".
  A picture cut within the range keeps it; one cut outside resets it to the version cut on.
  `@SdkValue(GAME_UPDATES)`, a `GameUpdates` method: `FOLLOWS_LATEST` (the default) or `PINNED`. A screen marked
  `Setup.forcedUpdate()` is the game's own forced-update screen: a run that reaches it stops, and, when the bot follows
  the latest version, BotMaker updates the game (on a reference device as a new game layer, the run's copy stopped
  first); a pinned game is never updated. `RunBehaviour` gains its `updatesGame` component.
- **The renderer, Exact or Fast** (2026-12-06): `@SdkValue(RENDERER)`, a `Renderer` method in `Sdk.java` beside
  `referenceDevice()`. `EXACT` (the default) draws in software, the same pixels on every PC; `FAST` draws on the
  graphics card, for 3D games too slow otherwise, and its editor says pictures may differ slightly on other graphics
  cards. Each is a reference device of its own on a PC, and a run of a `FAST` bot plays only on the fast copy. On
  `FAST`, a picture that only just failed to match (within 0.15 of the confidence asked) is a warning carrying its
  screen, picture and score, once per picture per run; the Reports tab lists them in *Pictures the graphics card
  moved*, and the run goes on.
- An APK installed on the reference device from the Games tab is kept as a game layer (2026-12-06, shared's
  `Layers.fromFile`): it outlives the read-only copy it was installed on. The install waits until no copy of the
  reference runs.
- A bot names its reference device (2026-12-06): `@SdkValue(SdkValue.Id.REFERENCE_DEVICE)`, a `ReferenceVersion`
  method in `Sdk.java`, `ANDROID_34_V1` or `NONE`. Picking an emulator app as the launch target names
  `ANDROID_34_V1` when the bot named none. The emulator's look, size and density now come from that reference's
  recipe, not the bot, and a run of a bot naming one is refused on any other device, naming the reference it needs.
  **Breaking:** the ids `DENSITY`, `LOCALE`, `FONT_SCALE`, `DARK_THEME`, `ROTATION`, `ANIMATIONS` and `CLOCK_24H`,
  the `Rotation` type and the assistant's `setup set_density` are gone, with no deprecated release; Studio's upgrade
  keeps a bot's old methods unmarked while it names them.

- A standalone look's markers tell its screen (2026-12-05, the user's call): a look marked `standalone()`
  (`edit_map look_when standalone`) shows its screen by its own markers, the screen's absent markers ruling it out.
  A page another device draws otherwise is a standalone look of one screen; a decoration look keeps needing the
  screen's own markers.
  A field only a look shows can be reshaped (a button made a text field) or removed: the look's reference to it is
  let go first, so the host no longer refuses the field as "still used".
- An emulator's frame starts below its status bar (2026-12-05, the user's call): `EmulatorSource` cuts the bar off
  each frame it hands out (`internal/emulator/ContentTop`, the height asked every 1.5 s) and moves taps, drags,
  scrolls and the tree back down. The same page sat 63 px lower on an Android Studio emulator than on Waydroid, so
  every marker was looked for outside its 60 px margin; a picture cut on one now holds on the other.
- Android Studio's emulator is listed again (2026-12-05): the Emulators and Accounts windows show its virtual
  devices on Windows and Linux beside LDPlayer or Waydroid, so one can be configured as an instance and serve as a run's
  place.
- Fact scopes (2026-12-05, plan `2026-12-04-params-variants.md` phase 5e): `@Facts` moved to bot-api
  (`com.botmaker.bot.params.Facts`, a fact being the bot's whatever its plugins); the SDK's own
  `com.botmaker.sdk.api.params.Facts` is deleted outright, so a bot imports bot-api's. `@Facts(scope = …)` names the
  `keys.Key` types a group's facts are filed by beside the run's world, `Key.Identity` by default, so what one account
  read is that account's in that world, and `scope = {}` shares it across the world's accounts. `Refresh.isFacts` is
  gone.
- Worlds (2026-12-05, plan `2026-12-04-params-variants.md` phase 5d): launch targets that share accounts and data are
  one world, kept as this PC's value `WORLDS` beside the account book, and linked or unlinked in the Accounts window's
  launch-target panel. A run's scope is its world (`GameAxis.WORLD`), and it holds the world's session lock: the world
  and the rule's keys, the run's identity by default (`Account` and `GoogleAccount` are now `Key.Identity`s, and a
  `none()` value is no identity), one run per session unless the rule admits more. A key is any type the bot's author
  makes, so the SDK knows no server.
- What a run holds on this PC is a typed lock (2026-12-04, plan `2026-12-04-params-variants.md` phase 5c): the
  desktop's pointer `(POINTER=pc)`, an emulator instance `(INSTANCE=name)` and a desktop window `(PC, WINDOW)`,
  axes of the SDK's `HostAxis`, taken through the contract's `RunLocks`. A run dealt an Android place holds its
  instance's lock, so a lone run there is refused by the same lock. The instance's old key of an SDK before places is
  no longer taken.
- A bot another bot calls no longer takes the caller's place and capture (2026-12-04, plan
  `2026-12-04-params-variants.md` phase 5): the values it runs on when called are kept for it by the top bot, and the
  top run's pool row reaches it through the plugin parameters both have.
- A fact outlives its run again (2026-12-04, plan `2026-12-04-params-variants.md` phase 4): BotMaker keeps it on this
  PC with the time it was read, filed by the run's `Account` (`@Facts` is `@Param.KeyedBy(Account.class)`), and the
  next run with that account starts knowing it; a run with another account does not. A group keyed by something else
  says so itself, `@Param.KeyedBy(…)`. Nothing writes into the bot's `params/` (plugin-host's `RunParams` is gone).

- **A call can set a called bot's parameter to a value of the SDK's types** (2026-12-03), such as
  `Bots.googleSignOut().account(me)`.

- **The 11 tuning settings are values of `Sdk.java`** (2026-12-03): `foundDelay`, `notFoundDelay`, `randomClicks`,
  `confidence`, `compareMargin`, `maxRounds`, `patience`, `frozenAfter`, `stuckAfter`, `restartCap` and
  `restartsWithin` are `public static` methods of the bot's `Sdk.java`, no longer `@Param`s of the `Settings` group.
  `gameRunsIn`, `takeOver`, `displayBackend` and `inputBackend` stay parameters. Nothing converts a value: a bot that
  tuned `Settings.confidence()` runs on the default until it sets `Sdk.confidence()`. `set_setting` names the new place.

- **The game's `account` is no longer listed** (2026-12-03): the deprecated SDK parameter `Game ▸ account` showed in
  the Parameters window although nothing reads it, so a value set there reached no bot. A bot's own `GoogleAccount`
  parameter is the one its runs and the bots it calls take.
- **An account no run is dealt** (2026-12-03): the user's own account stays in the account book, to sign in with by
  hand, but no pool deals it, nor a game's account that signs in with it, and the account pill no longer lists it. The
  `accounts` tool's `deal` sets it (`dealt: false`) and `list` says `never dealt`; the Accounts window's Save of a
  launch target's account keeps it. A book written before reads as before: every account dealt.
- **The assistant keeps this PC's account book** (2026-12-03): the `accounts` tool lists the book in its order, each
  account by its ref (`google:main@gmail.com`, `launch-target:<target>/<name>`), and adds, moves one first, links a
  launch target's account, records or takes off a Google account's alias and sets its verification, as the Accounts
  window does, each change one step of this PC's undo. It removes only a Facebook or mail account no configuration
  lists: one that may have a remembered password is removed in the window, which forgets that too. It never reads or
  takes a password. `first` decides which account a single run is dealt: a deal follows the book's order.
- **A text field beside a picture** (2026-12-03): `TextField.beside(Pictures.TITLE, 0.0, 7.6)`, a field with no
  picture of its own pressed at an offset from an anchor, as `Button.beside` is. The map reads and edits it. A field
  still written `Button.beside(…).clearing()…typesParameter(…)` is missing from the map, and no `@Migrate` rule
  rewrites it, since a rule sees its receiver only whole: it is moved to `TextField.beside` by hand.
- **`GoogleAccount::login` names the dealt Google account** (2026-12-03): a sign-in goal, a row test or a way's pick
  given `GoogleAccount::login` writes the SDK's class, imported, as with `Account::login`. Before, the goal was written
  with no import and the pick added a parameter group `GoogleAccount` of the bot's own.
- **A Google account is the bot's own parameter** (2026-12-02, spec `2026-11-30-linked-parameters-design.md`):
  `api.signin.GoogleAccount` (`GoogleAccount.of("a@gmail.com")`, `none()`, `login()`, `password()`, the same secret
  as the book's `Account.google`). Declare `public GoogleAccount account()` in a group of `params/bot/`: its editor
  offers the account book's Google accounts, and several runs at once are each dealt a different one
  (`SdkPools.GOOGLE_ACCOUNTS`, after the place, the one a launch target's account playing there signs in with
  first). A bot that calls another may link its own to the called bot's. `SdkValue.Id.ACCOUNT` is deprecated for
  it; the SDK still declares and deals `account()` until the bots move off it, and the release after deletes both.
- **A called bot plays where its caller plays**: `place()` and `captureSource()` follow the caller into a called
  run; the launch target stays the called bot's.
- **A run presses nothing of a screen it has left** (2026-12-02): a step's press clicked its button wherever its
  picture matched, so a page the map lacks with a look-alike in that spot took the click (GoogleSignIn's Sign-in
  stopped, whose Try again a step of Enter password pressed). A press now first looks at the frame it presses on:
  when it shows neither its screen's markers nor any other screen of the map, it presses nothing and answers not now,
  and the run treats the page as unknown. A tab's or a way back's press on the screen holding its field still goes.
- **An absent marker may be cut on the page it tells apart** (2026-12-02): `edit_map add_marker … absent` and
  `crop_pictures` with `marker: absent` refused a picture the game showed, even when the game showed another screen
  that picture marks, whose markers the target's fit too (Wrong password over Enter password). It is now kept then,
  and refused only when no such other screen shows.
- **A button is never taken for one that looks like it** (2026-12-02): `Button.unlike(List.of(Pictures.TRY_AGAIN))`
  names other buttons' pictures. At the spot where the button matched, each is scored, and when one matches as well,
  within the bot's compare margin, that spot is not the button: Google's Accept no longer passes for Try again (0.82).
  Each copy of a repeated button is judged on its own spot. It is no look: no marker, no state, no `allLooks()`.
  Discovery writes it too: `edit_map set_input` takes `unlike` (picture names; `[]` clears), refusing a picture the
  bot lacks or one of the button's own, and `read_map` shows it as `unlike try_again`.
- **A field typed beside a picture is tried by its field** (2026-12-02). `try_input passwordField` answered "No
  picture called" for Google's password field, `Button.beside(SHOW_PASSWORD, …).clearing().submitting()`: a field it
  types into is a `TextField`, which the spot lookup skipped (and the anchor's cast would have thrown on).
- **A cut says its look-alikes on the other screens** (2026-12-02). `crop_pictures` with a screen also scores the new
  picture on every other screen's shot, near its place, and names each twin found over the run's confidence (`try_again
  on Try again (0.82)`) with the ready `set_input … unlike [try_again]` call; a twin the button is already unlike is not
  said again. `which_screen` flags a found picture that is a button only of screens not shown. The advice to hand-write
  `whileFindCompare`/`clickCompare` is gone from the tools and the guide.
- **A run that walks round screens it has seen is stuck** (2026-12-02). Reaching any other screen than the last one
  counted as progress, so a run going email, password, 2-Step page and back again never reached its stuck time and
  retried for good. Now only a screen not reached since the last goal met restarts the clock.
- **Every account of the book is offered** (2026-12-01, the user's call): the `account()` pill lists, and several runs
  are dealt, every account the Accounts window keeps (game, Google, Facebook, mail), whatever the bot plays. Until
  then a bot got only its games' accounts, and the Google ones only when it launched Google Play services, so a bot
  of Android Settings was offered none.
- **A row of the user's own is picked without the tree** (2026-12-01). `edit_map add_readout` takes `shape` and
  `component`: each copy of its anchor picture becomes one row of that `Shapes` record, the words in its box read by
  OCR on each copy (`Readout.each`), the record declared when the bot lacks it. `way_pick` then takes a repeated
  picture button whose screen reads such rows, and a part of a record parameter (`Account::login`, the dealt account's
  login) names the row to press. `read_map live` says a shaped readout's rows. `edit_map add_fact` with `holds rows`
  keeps those rows as a list fact (`List<Shapes.X>` in `params/`), which `edit_goals fact` tests with `has` or `lacks`
  (`Shapes.GoogleAccount::email=Account::login`): a sign-out goal stays a plain fact's test.
- **A bot names its emulator's whole look** (2026-12-01). `Sdk.java` gains `locale()` (`"en-US"`, set on each emulator
  app of `launchTargets`), `fontScale()` (1.0), `darkTheme()` (true), `rotation()` (a new `Rotation`, `PORTRAIT`,
  auto-rotate off), `animations()` (1.0) and `clock24h()` (false). A map cut under one look misses under another, so a
  run sets them at its start, and the look and act tools before they read or press, and each puts the user's own back
  after (`internal.emulator.DeviceLook`, as `EmulatorSize` does for size and density). A bind writes them into an
  existing bot.
- **A new bot's `Sdk.density()` is 420** (2026-12-01). It was 0 (the density scaled with the screen), so an Android app
  read by its tree could open in its tablet layout, and a map cut before `set_density` was cut at the wrong one. Set
  the density before mapping. An existing bot keeps what it has; `setup set_density` changes it.
- **`read_map` shows one screen whole** (2026-12-01). With `screen`, it lists the screen's marks (field, finder, absent)
  and its actions (each `Do` by field: the input it presses, goals, needs, order, retry), beside its inputs and
  readouts. A text field's trait names what it types by its reference (`types the secret Login::password`), never a
  value, and no longer says it types the body's text when a parameter or secret is typed. New `live` (with `screen`):
  which marks and pictured inputs the game shows now, and what each readout reads, by the map's own finders, never
  the UI tree. A text field is only looked for, never read.
- **`Setup` tells a screen by its parts only** (2026-11-30). The four lists deprecated since v1.10.0 are deleted:
  `Setup.markers`, `absent`, `texts` and `elements`, with `Setup.firstMarker` and the `edit_map` `move_markers` edit.
  A screen is told by its `Mark` fields and by inputs or readouts made `.marking()` or `.absent()`. A bot still
  calling a deleted list stops compiling there; give that screen `Mark` fields instead. `ScreenVariant.markers` is
  unchanged.
- **`Setup` states its kind once** (2026-11-30, spec `2026-11-30-screen-model-design.md`). `Setup.kind()` answers
  one `Kind` (`Page`, `Start`, `Popup`, or `Inside(panelOf, tab)`) in place of four flags that could disagree; the
  rest is held in three groups, `Ways` (way in, other ways, way out), `RunBehaviour` (loads, takes, needs you, says,
  shows, refuses) and `ExploreNotes` (notes, reached, owes, card, picture, all cut). `isPopup()`, `isStart()`,
  `panelOf()`, `isTab()`, `from()`, `loads()`, `notes()`… still answer, and every chain method keeps its name and
  clearing rule. A bot's `Setup.named(…)` chains need no change.
- **`TextField`: a field you type into is an input of its own** (2026-11-30, spec `2026-11-30-screen-model-design.md`).
  `TextField.of(picture)` finds its field as a button is found, then types: `.types(Words)`, `.typed()`,
  `.typesParameter(…)`, `.typesSecret(…)`, `.submitting()`, `.clearing()`, with the same traits and `.place(…)` as a
  button. `Input` permits it, walks, the explorer and the map tools read it as the button it is pressed by
  (`TextField.button()`, `Input.buttonOf`). Typing leaves `Button`: `types`, `typed`, `typesParameter`, `typesSecret`,
  `submitting` and `clearing` on a `Button` are `@Deprecated(forRemoval = true)`, return a `TextField`, and have a
  `@Migrate` rule; the next release deletes them with `Button.typing`. Studio writes a field as `TextField.of(…)`
  (picture or words), and *Types text* in the map window and `set_input` turn a button into one. A field found beside a
  picture or by an element is not written as a field yet.

- **`Traits`: what every input says besides how it acts, in one record** (2026-11-30). `Button`, `Hotkey`, `Scrolling`,
  `Custom` and the deprecated `Strip` and `Tree` each hold one `Traits` (tried, leaving, info, verdict, occasional,
  locked, when, failed) in place of eight components, so a trait is written once. `Input` gains `traits()` and
  `with(Traits)`; `isTried()`, `verdict()`, `locked()` and the rest still read the same, and `.leaving()`,
  `.never(…)`, `.when(…)` and the other chain calls are unchanged, so a bot's Java reads as before. Only code that
  called a record's canonical constructor with the eight traits (`new Hotkey(combo, false, …)`) changes.

- **`Finder`: one answer to how a part is found** (2026-11-30, spec `2026-11-30-screen-model-design.md`). `Mark`,
  `Button`, `TextButton`, `Readout` and `Scrolling` each say it with `by()`: a picture, words, a node of the app's tree,
  a spot beside another finder, or an area. `Button` and `Mark` now hold it (`Button.picture()`, `beside()`, `element()`
  and `Mark.picture()`, `caption()`, `element()` are views of it; `readout` and `Scrolling` follow).
- **`TextButton` is a `Button` found by words** (2026-11-30). `Button.of(Caption)` replaces `TextButton.of(Caption)`,
  which stays `@Deprecated(forRemoval = true)` with a `@Migrate` rule; the next release deletes both. The sample bot
  moved.
- **`read_map` and the audit say a screen mapped by the UI tree** (2026-11-30, the user's rule: a screen is mapped by
  pictures, words and spots; the tree only informs). Each screen with a part found by a node of the tree is listed,
  field by field, with what to put in its place.
- **The plugin closes quietly in a shutdown** (2026-11-30). Letting go of a screen map that was never opened, from a
  JVM shutdown hook, loaded the map's preferences and failed with `Shutdown in progress`; they now load on first use.
  Closing with no map open no longer touches JavaFX at all, so a headless core logs neither `No toolkit found` nor
  a toolkit failure when it ends (2026-11-30, plan `2026-11-30-core-coexistence.md` phase 8).

### Changed

- Built against botmaker-shared 0.13.0 (was 0.12.0).
- Built against botmaker-session 0.11.0 (was 0.10.0).
- Built against botmaker-plugin-host 0.16.0 (was 0.15.0).
- Built against botmaker-plugin-basics 0.14.0 (was 0.13.0).
- Built against botmaker-plugin-parent 0.9.0 (was 0.8.0).
- Built against botmaker-java 0.6.0 (was 0.5.0).

## [1.13.0] — 2026-11-30

- **`try_input` types a secret with no run going** (2026-11-30). The assistant's own screen reader kept Android's one
  UiAutomation, so BotMaker's sign-in door read no screen and refused to type the password.
- **`try_input` never presses an input marked never** (2026-11-30). A run already refused it; the assistant's tool
  pressed it again, so a "Show password" button could show a typed secret. A member of a strip marked never is
  refused too.
- **🔭 Explore shows the live game with no run going** (2026-11-30). While the view is shown, a frame of the target is
  read once a second, with the screen its markers name and its readouts boxed, whether or not an explore run goes.
  The view only watches: an emulator keeps the size and density it shows, no app tree is read (so a run's secret
  typing keeps Android's reader) and no screen shot is saved. A screen is therefore named only by picture and word
  markers, at the size they were cut at. A website's page shows only while a run goes: reading it otherwise would
  start a browser.
- **🗺 Screens boxes a spot where it is pressed** (2026-11-30). A button beside a picture, and each cell of a grid, was
  boxed on that picture, hidden over its box: a screen whose marker anchors its field showed one box.
- **A run asks you on a screen it passes through** (2026-11-30). A walk that came to a screen only you answer
  (`needsYou`) and led on from it on its own waited there as on a loading screen, then called itself stuck and never
  asked. The walk now ends on such a screen: a plan asks at once and holds nothing off, and `Navigate.to` answers
  false.
- **Where and how the game runs, and its time zone, are picked, not read as Java** (2026-11-30). `BotSettings.Where`,
  `DisplayBackend` and `InputBackend` are declared types, each a pill of its constants by display name; `ZoneId` is a
  value of its own, its card saying `Europe/Warsaw` and its editor a search over every zone the JDK knows.
- **A goal tests a list of rows against a parameter** (2026-11-29).
  `Need.when(Progress::accounts).has(Shapes.GoogleAccount::email, Account::login)` holds while a row read whole into
  the list fact has that field equal to the parameter's value (text compared, stripped). `Condition.not(…)` of it is
  "no longer listed". The row test is unknown until the list was read, or while the parameter has no value or a blank
  one.
  - A shaped readout that finds no row on a screen it could read now keeps an empty list. Before, it was dropped as
    nothing read, so a "not listed" goal could never hold once the last row was gone. A tree that could not be read
    still keeps nothing.
  - The Goals view and the map's condition text say it as "accounts has Shapes.GoogleAccount::email is Account::login".
  - The assistant writes it: `edit_goals` `fact` with `test` `has` or `lacks` and `limit`
    `Shapes.GoogleAccount::email=Account::login`. `lacks` writes the `Condition.not(…)`. `list_goals` reads either one
    back.

- **The assistant writes any goal and what serves it** (2026-11-29). `edit_goals` gains two actions:
  - `done`: a goal met once a screen's action went through, `Goal.done(() -> Screens.X.field)`;
  - `fact`: a goal testing a fact the bot reads, `Goal.of(Need.is(Progress::guildJoined))`, by the 🎯 Goals window's
    shortcuts (`at_least`, `at_most`, `above`, `below`, `equal_to`, `is`, `not`).

  A sign-out or any other bot-specific state is the bot's own fact, not an SDK check. The three goal tools moved
  to `plugin.plan.PlanTools`. The new tool `edit_plan` writes what the 🎯 Goals window writes:
  - `press`: a screen's action that presses one of its inputs and serves a goal, `Do.press(input).serves(Goals.X)`;
  - `new_plan`: a plan;
  - `tier`: moves a goal into a tier of a plan;
  - `first`: an action tried first.

  Before this, an assistant could map a bot but not give it work.
- **An action calls another bot** (2026-11-29): `Do.press(signIn).then(Calls.bot(Bots.GOOGLE_CHOOSE_ACCOUNT))` runs
  the bot your pom links once the press went as the map says, and waits for its end. A call that fails fails the
  press, kept as one that did not work and tried again by its `onFail`; `Navigate.press` answers `LEFT` for it. A
  call that is stopped stops your run too. Studio does not show the call on the canvas yet.
- **A plan that cannot go on ends the run failed** (2026-11-29): a stuck plan, or one needing goals nested too deep,
  ends through `Ending.fail` with its words, so a bot calling yours gets them as its call's result. Before, it ended
  like a stop. `Ending.fail` from a bot's own code ends the run too, past every recovery.

- **`Params` and `Secret` moved to `botmaker-bot-api`** (2026-11-29, spec `2026-11-29-bot-contract-design.md`), with
  `@Param`, `@Pools`, `Pool` and `Claims` from the contract: `com.botmaker.bot.params.Params`,
  `com.botmaker.bot.secrets.Secret`. A condition on a parameter is `Need.when(Progress::level).atLeast(5)` now, was
  `Params.when`; `Need.When` was `Params.When`. bot-api's `Params` keeps a run's memory itself; the SDK writes what it
  keeps into `params/` (`RunParams`, bot-api's `ParamsWriter`) and reads facts again (`SdkRefresh`, its `Refresh`),
  both registered by `ServiceLoader`, so a run reads and writes parameters as before. A bot naming the old ones is
  repaired by Studio's upgrade like any code that no longer compiles.
- **A screen that needs you says where, in your words, and what it shows** (2026-11-29, the user's call):
  `Setup.needsYou(NeedsYou.ELSEWHERE).says("Tap the number on your phone").shows(Elements.NUMBER)`. `NeedsYou` moved to
  `api.screens` and is now where the user acts, `ON_SCREEN` or `ELSEWHERE` (`UNKNOWN` reads only); its old kinds
  (`PHONE`, `CAPTCHA`, …) and the deprecated `SignIn.needsYou` are gone, and a bot naming them is repaired by Studio's
  upgrade like any code that no longer compiles. A run that reaches the screen says the sentence (with the element's
  words, "…: 64") to the trace and the sign-in door, again when the words change while it waits. edit_map's
  `set_needs_you(screen, where, says, element)` sets them (no `where` clears all three, `unknown` is refused);
  read_map prints each wait and each screen that ends the run.
- **A run tells its status** (2026-11-29, spec `2026-11-29-run-waits-on-you-design.md`): the goal at work, the plan's
  goals met of all, the screen and the place, and a 320 px still on a screen change, at most once each 5 s, never
  while a password field has focus. A wait tells its sentence with the readout element cut off the frame at full
  size (the still when the cut fails), and the card turns amber; a game on no screen of the map for 20 s says
  "A screen BotMaker doesn't know" with the frame. The sign-in door counts a prompt sent elsewhere after the password
  as Google taking it.
- **The SDK's own status view**: in Studio's run status, the instance's screen live with the readout framed on it,
  beside the plan's tiers with the goal at work marked; an ask's pictures become a picker that answers it.
- **edit_map's new_screen with no input adds a screen that shows by itself** (2026-11-28): one that follows its screen
  on its own (Google's terms page after the user approves the sign-in on their phone), as add_way's `none` way would.
- **try_input types into a field that types a parameter** (2026-11-28, the user's call): a step's `types` is typed
  in the field this once and never saved in the map, and its `secret`, a secret's name only (`google:a@b.c`), is
  typed by BotMaker's sign-in door on the instance the bot reads. The tool reads no parameter of the bot: such a field
  pressed with neither is refused instead of clicked untyped and recorded wrong, text into a secret field and a secret
  into a plain one are refused too (`ActTools.Typing`, `typingRefusal`).
- **A Google account's password is the secret its `Account.password()` names** (2026-11-28, the user's call,
  `GoogleSecrets`): Remember…, Apply and Fill accounts keep and read it as `google:<email>` among this PC's secrets,
  which the sign-in door types, so a bot's `typesSecret(Account::password)` field signs a book account in. A password
  the old `BotMaker Google` store kept moves there when first read, by a window or by the door, and leaves the old
  store only once kept.
- **A field with no id, words or label is listed and saved** (2026-11-28, `ElementNames`, `ElementRows`): Google's
  sign-in password input on Waydroid was dropped from list_elements, so it could not be saved. It is now the screen's
  one password field (`Element.passwordField()`), or text field, and listed as `"password field"` or `"text field"`,
  the words save_element takes.
- **A Google account its instance holds already is dealt last** (2026-11-28, the user's call, `AccountPool.left`):
  the Google sign-in bot is dealt one Android lacks first, signing in one it holds doing nothing.
- **The 🗺 Screens window comes back after a reload** (2026-11-28, `SdkWindows`, `ScreenMap.reopen`): a dev Reload
  or a rebuilt SDK jar closes it before the old classes go and opens it again on the view and screen it showed,
  instead of leaving a window that failed at its next view (`NoClassDefFoundError: GoalsView`).
- **The assistant lists and edits goals** (2026-11-28): `list_goals` says each goal's check; `edit_goals` makes a goal
  a sign-in check (`Goal.of(Accounts.signedIn(Account::login))`) or deletes one. A reference to the SDK's `Account`
  (a goal's, a field's `typesParameter`) is now written with its import.
- **The user's data is masked out of an element's shot; parts keep their size; the tools read text faster**
  (2026-11-28, from mapping Android Settings):
  - `save_element` asks, for a row of several texts, which are the user's (`users`, `[]` for none) and refuses the
    row until it is told. Their boxes are greyed on the shot and masked beside it (`elements/<name>.mask.png`), and
    every match of the shot compares only the app's own pixels: a row whose count changed still matches.
  - `Inside.of(part, across, down, wide, tall)` keeps a part's size in boxes; the writers save it, and 🗺's panel
    draws a part at its real rectangle in its area. `Inside.of(part, across, down)` stays and holds no size.
  - A click's answer on an app says the words its tree shows where the screen changed, exact and with no OCR (a
    dense screen such as Contributors took 30 s). On a target with no tree, the tools read a full-size frame's text
    without the 2× upscale: the same lines, 1.5 to 5 times faster.

- **A toggle is a fact; keys come last; a press that leaves the app is said** (2026-11-28, from mapping Android Settings):
  - `Readout.checked(element)` reads whether the switch in an element's row is on, so a `boolean` fact holds its
    state. `save_element` on a row holding a switch writes, beside its button, that readout (`<button>On`) and a
    `Switches` fact read off it.
  - `try_input` on such a button reads the switch, presses, waits for it to flip, presses again and waits for it to
    read as before. A switch that does not come back stops the call and says how it reads now.
  - A walk takes a key (a `Hotkey` way, or a way back by Escape, Android's Back) only when no way without one leads
    there. A screen only a key reaches is now planned. A key that lands off the map ends the walk saying what is in
    front.
  - A popup whose only way out is a key is closed by it, after its buttons and Android's Back.
  - `edit_map use_as_back` takes `key`: `Escape` makes that key the screen's way back.
  - `try_input` reads the app in front before and after a press. A press that opens another app writes nothing: it
    says "left <app> for <package>", presses Android's Back to come back, and offers `never` or `opens`.

- **The assistant's map tools answer more precisely** (2026-11-28, from mapping Android Settings):
  - `read_map` checks a list row against its area's whole content, cut to the content's width, so a row's shot no longer reads as missing.
  - A marker set that sits inside another names every part it could make absent.
  - `survey_area` started at a list's end goes back to its start first, and scrolls back when it fails.
  - `save_element` refuses an id of the app's frame, or an id another screen is told by, as a screen's only marker.
  - It asks whether words holding a number are the user's.
  - A box read off the shrunk screenshot is answered with the factor to multiply by.
  - A mistyped picture, element or input name gets the names it likely meant.
- **A screen can hold scrolling areas** (2026-11-28): a `Scrolling` field is a box of the screen that scrolls,
  `Scrolling.of(Area.ofFrame(0, 0.15, 1, 0.85), Scroll.wheel(-3)).tall(2.5)`, its content as wide and tall as
  `wide`/`tall` say in boxes. The area places its buttons and readouts in its content by their finder,
  `.places(List.of(Inside.of(Elements.RECENT_APP, 0.5, 1.8)))`, the parts themselves plain fields in any order; a
  place no part is found by is named by `read_map`, and removing a row's last part drops its place. `Area.ofFrame` measures a box from the frame's edges, for a screen with no picture that stays. The
  assistant refuses a marker of a part inside an area: it scrolls away. Walking to such a part comes later. Frames
  taken one scroll apart are put back together into the area's whole content (`internal.screens.Stitch`): the box is
  where two frames differ, each crop is placed by phase correlation, each point takes the colour its most central
  views agree on, so a floating button, a search bar pinned over the list and the fade under the navigation bar are
  left out (no faded row titles or stray bars at each seam), a
  list that shows no end within its most scrolls is endless, and a two-way area is put together row by row. The
  assistant's `survey_area {screen}` maps one: it scrolls the area to its end and back, saves its whole content
  beside the screen's shot (`screens/SETTINGS@list.png`), writes the `Scrolling` field with its box (from the
  screen's marker when it shows outside the area, else of the frame) and size, and lists each line of text the content
  holds with its place in boxes. `read_map` says each area's content size, or that it is not surveyed. A button or
  readout `save_element` saves, and a button `crop_pictures` cuts, inside a surveyed area is placed by the area,
  found by matching the area's view on its content; saved again, a row keeps its one field. `read_map` checks such a part on that content, so a row
  below the fold is no longer "not on its shot", and `list_elements` reads the content's words too.
  `edit_map remove_marker` now takes one element marker off a screen told by several. A run presses such a part out
  of view by walking to it: the area's view is found on its content and the area scrolled by the difference, a
  scroll at a time, until the part's place shows inside the box; `try_input` and `go_to_screen` walk to it the same
  way. 🗺's panel draws a surveyed area through its whole content over its box on the shot, scrolled in place by the
  wheel with a bar showing where, each part placed in it boxed at its place; the picked part's Where says its area,
  place and finder; and ⋯ Screen ▸ *Survey a scrolling area…* surveys one by hand. The wheel over any box drawn
  over the area scrolls the area, never the panel; a part seen inside a surveyed area but not placed in it (saved
  before the survey) is no longer boxed still over content that scrolls: it is listed under the shot, *Not placed
  in list:*, until it is saved again.
- **`Strip`, `Tree` and `Node` are deprecated for an area holding its buttons** (2026-11-28): an area may hold
  pictures not yet placed in its content, `Scrolling.of(Area.ofFrame(0, 0, 1, 1), Scroll.wheel(-5)).holding(…)`,
  and a run scrolls to one the way it scrolled to a strip's member, with the area's traits. `survey_area` places
  each held member it finds on the content (the area places it) and lets it go. `edit_map group` writes
  such an area for a group that scrolls. Studio's upgrade rewrites a bot's strips and trees by the SDK's `@Migrate`
  rules: a strip is an area over the frame holding its members, a tree one both ways holding its nodes' pictures,
  its links and offsets dropped. The next release deletes the three types.
- **The assistant's `scroll` works on an emulator** (2026-11-28): it swipes 120 pixels per notch at the point, as a
  run scrolls one, instead of refusing with "a scroll needs try_statement".
- **The assistant walks to a row it picks by a parameter** (2026-11-27): `save_element` with a `shape` and `as:
  button` saves the row as a repeated button too, `Button.of(Elements.RECENT_APP).repeated()`. `edit_map way_pick`
  gives a way in through that button a `Pick.where(Shapes.RecentApp::name, Choices::app)`, adding the run parameter
  when the bot lacks it, so `go_to_screen` presses the row whose name holds the parameter's value. A sample row's
  clue now holds a part some of its copies lack (`Element.byId("icon_frame").having(Elements.RECENT_APP_LAST_OPENED)`),
  so *See all 29 apps*, which shares the row's frame, is no row. `which_screen` shows a shaped readout's rows
  (`1 rows: RecentApp[name=Brave, lastOpened=…]`).
- **An element found by words it contains** (2026-11-27): `edit_map set_clue` gives an element of `Elements` one
  words clue, `containing`, its other clues kept: *See all 29 apps*, whose count is the user's, becomes
  `containing("See all")`.
- **`ShapeField.Of` is `ShapeField.Accessor`** (2026-11-27): the palette keys its imports on a simple name, and
  `Params.Of` already holds `Of`. Nothing released named it.
- **A row is read whole into a shape** (2026-11-27): a shape is a record of the bot's own, `Shapes.RecentApp(String
  name, String lastOpened)`, and `Readout.element(Elements.RECENT_APP).fields(ShapeField.of(Shapes.RecentApp::name,
  Readout.element(Elements.APP_NAME)), ShapeField.of(Shapes.RecentApp::lastOpened, Readout.element(Elements.APP_SUMMARY)))`
  reads each copy of the row, from the top, into one record: each field is the part found inside that copy, else
  inside the row a person taps around it. A field the row lacks reads its blank (`""`, `0`, `false`, an empty list,
  no constant). `Navigate.reads(readout, Shapes.RecentApp.class)` gives the rows; into a `List<Shapes.RecentApp>`
  fact, `.into(Progress::recentApps)` keeps them all in the bot's private params, and a `Shapes.RecentApp` fact
  keeps the first. What the row shows is the user's own: neither the map nor a marker holds it. A field's readout
  feeds no fact and names nothing (`into`, `staleAfter`, `subject` stay on the whole row's). `Readout` gains the
  component `fields`; a fact may no longer be a `List<String>`: a list is a list of a shape.

- **`Shapes` is the SDK's** (2026-11-27): the class of shapes is marked `@SdkValue(SdkValue.Id.SHAPES)`, a set of
  records Studio creates empty when a bot has none. Mark a hand-written `Shapes` so: an unmarked one at that path is
  not marked for you.
- **The assistant saves a list of the user's as a shape** (2026-11-27): `save_element` takes `shape`, JSON naming the
  record and the words each component shows in the row picked (`{"shape": "RecentApp", "fields": {"name":
  "Chrome"}}`, a nested list as `{"each", "shape", "fields"}`). It declares the records in `Shapes`, or reuses one
  that holds those components, saves each row and field by the app's own id or web role, never by its words, and
  puts the readout on the screen; a row or field only its words tell is refused. `read_map` says a shaped readout
  as that JSON. `data: true` refuses a save by the user's words, and a save, `add_marker` or `add_way` whose words
  a shaped readout of that screen reads now is refused.

- **A picture game's rows** (2026-11-27): `Readout.each(Pictures.FRIEND_CARD).fields(ShapeField.of(Shapes.Friend::name,
  Readout.text(Area.of(Pictures.FRIEND_CARD, 0, 1, 1, 0.5))))` reads each copy of a picture as one row of a shape,
  every field an area measured from that picture and placed on each copy in turn, read by OCR or digits; a field OCR
  cannot read is blank. A `repeated()` button of the same picture, with no other look, is pressed by a field's value
  (`Pick.where`). A field measured from another picture, or read from the tree, is refused.

- **The explore crew tells the user's data apart** (2026-11-27): the Reader's prompt says what the user's data is (a
  list's items, counts, times, names) and saves such a list as a shape, its `apply_edit save_element` edit taking
  `shape` as a JSON object. `list_elements` takes an optional `screen` and marks each row whose words that screen's
  shot does not show as whole words, read by OCR: "changed since the shot, likely the user's". A label never drawn
  is not marked, and a shot that reads few of the rows marks none.

- **A row is picked by a field's value** (2026-11-27): `Navigate.press(Screens.SETTINGS.recentApp,
  Pick.where(Shapes.RecentApp::name, Choices::app))` presses the copy whose row, read whole by the screen's readout of
  that shape on the button's element, holds the parameter's value in that component, text compared stripped; the
  parameter is the bot's own, usually one the person running it changes during a run. No row holding it, or a
  parameter with no value, presses nothing and says the button is not shown; a screen that reads no rows of that shape
  on the button's element refuses the press as not now. A way through such a button is taken through any of its rows.

- **A shape holds shapes** (2026-11-27): a field's readout may itself have fields and reads its rows inside each row,
  to any depth. A bot whose `Shapes` has `Badge(String label)` and a `RecentApp` with `List<Badge> badges` writes
  `ShapeField.of(Shapes.RecentApp::badges, Readout.element(Elements.BADGE).fields(ShapeField.of(Shapes.Badge::label,
  Readout.element(Elements.BADGE_LABEL))))`: a `List<Shapes.Badge>` component takes every badge of the row, from the
  top, a `Shapes.Badge` the first. A badge's fields are looked for inside that row only, and a row with none has an
  empty list, or a badge whose every component is blank, never another row's. A nested field whose component is
  neither that shape nor a list of it is refused, as is a plain field into a record or a list.

- **A section's rows are found by where they sit, not by their words** (2026-11-27): `Element.after(heading)` and
  `before(heading)` find every node between two headings, where `below` finds only the nearest one, and
  `having(part)` keeps those whose row holds the part. A list of the user's own, recent apps or friends, is mapped
  without naming any of them: `Element.byId("title").after(Elements.RECENTLY_OPENED_APPS).before(Elements.GENERAL)
  .having(Element.byId("summary"))`, each node a copy of a repeated button.

- **A screen's way back, clicked on 🗺 Screens, goes to the screen it returns to** (2026-11-27): Android Settings'
  Navigate up only picked its row.

- **A bot names the emulator density its app is laid out at** (2026-11-27): `@SdkValue(SdkValue.Id.DENSITY)
  public static int density()` in `Sdk.java`, in dpi. A run and the look and act tools set it with `wm density`,
  whatever the screen size, and put yours back when they end, as they do the size. Android Settings shows one pane
  at 420 on a 1080-pixel-wide Waydroid and two at its own 180. `0`, the default, keeps the density scaled with
  `Sdk.screen()`, so a picture-only game is read as its pictures were cut. Claude sets it with the `setup` tool's
  `set_density`.

- **An app's screens are marked by elements first** (2026-11-27): an app lays itself out by density, and a density
  change moves every picture, so a screen told by pictures alone is lost. `edit_map add_marker` takes `element`, one
  of the bot's `Elements` (`Elements.WIFI_TITLE` or `WIFI_TITLE`), beside or instead of a picture, `absent` too. The
  explore crew's `apply_edit` takes `tool` `save_element`, a row of the stop's tree saved as a marker, a button or a
  readout; the writer saves it only when the stop's tree held that row, and refuses a stop that read no tree. The
  Reader's prompts mark by element whenever the stop lists elements, by picture only when it has none. `read_map`
  says of each screen of an app with a tree told by pictures alone: "marked by pictures only: a density change loses
  it; mark it by an element".
- **The tools see the bot's own size and density** (2026-11-27): the look and act tools, 🗺's board and the explore
  crew bring an emulator to the bot's screen size and its scaled density before they read or press, as a run does,
  so a picture-only game is read at the density its pictures were cut at. The `wm` commands are said once per
  emulator and size; closing the project puts back what the user had. A run that starts meanwhile finds the size
  already set.
- **A toggle named by its row** (2026-11-27): a toggle, checkbox or switch with no words of its own (Android
  Settings' shared `switch_widget`) is listed by its row's title, `Toggle "Airplane mode"`, instead of a bare
  `Toggle`; one in no row stays bare rather than borrow a list's first text.
- **Back and Home on an emulator by hand** (2026-11-27): the assistant's `key` tool presses Android's own keys on an
  emulator instead of refusing: Escape is Back, Home is Home, and Enter, Tab, the arrows, letters and digits are
  Android's keys of the same name.
- **The explore crew waits out your usage limit** (2026-11-27): a Reader or Evaluator session that Claude's usage
  limit refuses no longer spends one of the stop's three tries. The Coordinator leases nothing until the limit resets,
  the run is not ended as stuck meanwhile, and 🔭 Explore says "⏳ usage limit until 14:30".
- **A game that logs in with Google needs no second account** (2026-11-27): in the Accounts window's Launch target
  segment, pick the Google, Facebook or mail account it signs in with and leave the name blank: the account is that
  one's. Its password stays the sign-in account's, so the panel offers none, and the row says "signs in with Google"
  rather than the address twice.
- **An account follows its instance's rename** (2026-11-27, run places phase 7e): renaming an instance in the
  Emulators window moves each launch target's account that plays at it to the new name, and its last Google read with
  it, in the same undo step. An
  instance renamed or deleted outside BotMaker keeps its accounts' link as written: the Accounts window shows it with
  ⚠ ("plays at MEmu_9, which is gone"), and the deal takes such an account as playing anywhere.
- **The Accounts window keeps a launch target's accounts** (2026-11-27, run places phase 7d, layout B): a Launch
  target segment beside All, Google, Facebook and Mail lists the accounts under each launch target, the open bot's
  first, each with **+ Add**, and **+ Launch target…** for another. A row shows the account's name, what it signs in
  with and where it plays, and ⚠ with the reason when a link is broken (a place gone or not read, an account the book
  no longer has) or disagrees (the instance last read another Google account). Its side panel edits the name, *Signs
  in with* (a pick of the book's Google, Facebook and mail accounts), *Plays at* (a pick of this PC's instances, its
  desktop and its game VMs), the note and the password, kept in this PC's credential store as the secret
  `Account.password()` names; a rename moves the password with it, and a removal forgets it.
- **Several runs are each dealt a game account, after their place** (2026-11-27, run places phase 7c): a bot that is
  dealt a place gets the parameter `Account account()` in its `Game` group (`api.signin.Account`: a launch target's
  account, `Account.of("emu-app:com.game", "main")`, with `.signsInWith(Account.google(…))`, `.playsAt(Place.android(…))`
  and `.note(…)` when it has them; `password()` names the secret this PC keeps for it). The SDK's second pool,
  `SdkPools.ACCOUNTS`, deals this PC's book's accounts for the bot's launch targets: to each row the account that plays
  at its place, then one that signs in with a Google account the instance last read, then one of no place; one that
  plays at another place is left out, and one that plays at an instance or game VM gone is dealt as of no place. An
  account kept for `emu-app:com.game@MEmu_1` counts for the game on any instance. The Runs window marks with ⚠ a row
  whose account plays at an instance that last read another Google account, or at a place gone. A bot
  with no account kept for its games is dealt no account, which every run shares, as before.
- **The account book keeps a launch target's accounts, and each instance's last-read Google accounts** (2026-11-27,
  run places phase 7b): a book entry of kind `launch-target` carries its launch target, the entry it signs in with and
  the place it plays at (`HostKnown.Entry`'s eight parts; a Google entry is still written as before), set by
  `HostBook.link`. A new value of this PC, `GoogleReads` in `Runs.java`, keeps the Google accounts each instance last
  listed and since when: the Emulators window's reads, a Google sign-in's end and a run's cold start on an instance
  write it, only when the accounts changed. Nothing deals these yet; the Accounts window lists no Launch target
  segment until phase 7d.
- **The SDK's run view offers Background mode to the host's Remote Pilot** (2026-11-27, pilot in core phase 5a): when
  the bot's settings run the game in a private display and its launch target can, `SdkRunView.background()` names the
  target and the display backend; core starts and stops the session.
- **The Remote Pilot shows each sign-in run's own emulator** (2026-11-27, pilot in core phase 4b-2): a run started for
  an emulator instance (`botmaker.capture.emulator`, as the Google sign-in is) is shown that instance, not the open
  project's capture.
- **Several runs of one game on your desktop each play in their own window** (2026-11-27, run places phase 6): a
  run claims the window it picks (`window:this-pc/<id>`), keeps it while it stays open, and passes a window another
  run claimed for the next one the bot's window identity names. A private display's or a game VM's windows are the
  run's own and claim nothing.
- **Removed:** the Remote Pilot's server, tunnels, token and window (2026-11-27, pilot in core phase 2c). The
  🎮 Pilot toolbar button, the Background-mode box and `-Ppilot` are gone, with Javalin and the `web.zip` pin; the
  core serves the pilot (`botmaker core pilot`), and Studio's own window returns in a later phase. A phone pairs
  again once.
- One run at a time takes over this desktop's mouse and keyboard (2026-11-27). Several runs at once may still share
  this desktop while they send their input in the background, but a second run whose `takeOver()` is true is not
  dealt it: it goes to a private display, or the Runs window says the pointer is held. A run that turns to take-over
  while it runs (`BotSettings.use`) claims the pointer first, and stops with "This run now needs the mouse and
  keyboard, which another run holds…" when another run has it.
- The SDK names what Remote Pilot shows of a run (`views(SdkViews.class)`): the bot's game window, emulator instance,
  monitor or the desktop, and why there is nothing ("The window “Firestone” is not open on the computer."). The first
  step of moving the pilot into botmaker-core; nothing changes for a bot. Its view also turns a telemetry frame into
  the message the phone draws (`RunView.overlay`). An emulator's address is looked up every 10 s, every 2 s while
  it is not found, not each time the host asks.
- The page a browser gets from Remote Pilot is the one a botmaker-pilot release attaches (`web.zip`), pinned in
  this module's pom, instead of a copy rebuilt by hand. The old copy still ships until the first pin.
- The SDK's pom names `botmaker-plugin-parent`, as every plugin's does. A bot gets the same dependencies; the
  published pom no longer lists the build's own properties.
- Remote Pilot sends each phone a heartbeat every 5 s, so the app can tell a dead link from a still picture.
- **A run never shares an emulator instance with another run.** A run that was not dealt its instance (▶ Run,
  `run_bot`) claims the one it plays on before its first click. When a run of several plays there already, it stops
  with "Pixel 10 is played by another run, or this PC's runs could not be read; stop it, or run on another instance".
  A run the host names an instance for (the Emulators window's sign-in) claims nothing: the host holds that instance.
- **Breaking: `Place` replaces `Instance`.** Where a run plays is `Sdk.place()`, a `Place`:
  `Place.android("Pixel 10")`, `Place.desktop()`, `Place.privateDisplay(2)` or `Place.vm("win11")`, each on this PC.
  Several runs at once are dealt places by the SDK's pool `PLACES` (it was `INSTANCES`); for now it deals only this
  PC's emulator instances, as before. `Instance` and `SdkValue.Id.INSTANCE` are deprecated for removal: Studio's
  upgrade removes a bot's old `instance()`, or keeps it unmarked while the bot's own code still names it, and adds
  `place()`; the SDK's `@Migrate` rule, read when a bot moves on from this release, rewrites a leftover
  `Instance.named(x)` to `Place.android(x)`. A value picked for `instance()` is not carried over: `place()` starts at
  the capture source's own instance. For this release a run claims its instance under both keys, so it sees a run of
  an older SDK; a pooled deal holds only the new key, so a run of an older SDK does not see it.
- **Several runs are dealt only places that can play the game.** An emulator instance is a candidate only when the
  bot lists an Android app (`emu-app:`), and this desktop, private displays (Linux, as many as this PC's memory holds
  at once, at most 8) and game VMs that are set up and can play it only when it lists a game this system runs (the
  runner's pick first). A Steam-only bot is no longer dealt an emulator instance, and is offered no "Create N
  instances". A bot that lists no game, or none this system runs, is dealt instances, as before. The place pill
  lists the same places. For an Android bot, why a place was left out shows in the "Create N instances" offer ("left
  out: Pixel 9: com.game is not installed"); a bot of this PC is told only how many places are missing. As
  Android's packages are not kept between reads, every instance still counts as never read. This desktop is dealt
  to any number of runs at once (`PluginPool.sharing`), and is listed last, so runs go to the private displays and
  VMs first; every other place goes to one run.
- **A run plays where it was dealt.** A run dealt this desktop, a private display or a game VM plays there, whatever
  `RunIn.where` and the `botmaker.session.where` property say; a dealt VM is the one it runs in. One run keeps
  `RunIn.where`, as its `place()` names no place until the runner picks one. `RunIn.where` now orders the deal: its
  kind first, so `MY_DESKTOP` puts every run on this desktop, and `PRIVATE_DISPLAY` (the default) or `VM` fills
  those first and this desktop after them. A bot whose game plays on this PC, not only on Android, now has
  `place()` too, so its runs are dealt one, unless its capture is a window set by hand, which is read on this
  desktop. A place this PC lacks (a VM picked on Windows, run on Linux) is ignored, and a VM since deleted gives way
  to the VM named otherwise.
- **An Android game's target names no instance.** 🎮 Game writes `emu-app:<package>` and makes the instance it was
  picked on the bot's `place()` on this computer; picking it again replaces the `@<instance>` an older bot wrote.
  A run plays on its place, else on the instance an older target names, else on the device a capture set by hand
  reads, else on the one instance running, else on this computer's only instance. Renaming an instance in the
  Emulators window drops the old name from the targets and moves `place()` to the new one; a target on a second
  renamed instance keeps that instance's new name, and `place()` is written first, so a refused write drops nothing. Checks, Launch, the
  Emulators window's *Used by* and the assistant's tools read the instance the same way.

### Added

- **A Google account of the book for the Google sign-in bot** (2026-11-28, spec
  `2026-11-28-parameters-side-panel-design.md`): the `account()` pill and the accounts pool offer the book's Google
  accounts when a launch target is Google Play services (`emu-app:com.google.android.gms`), and a bot with a game
  still only its game's; a bot with no target still shares no account.
  The pill ends with *Accounts…*, the book's window, when Studio shows one. A screen's field types the dealt account
  by its getters: `typesParameter(Account::login)` its address, `typesSecret(Account::password)` the book's password
  by its key, so a bot keeps no login of its own (`RunParams` reads a part from a value class's public getter, not
  only a record's component).
- **Phones in the Emulators window's read** (2026-11-26, spec `2026-11-26-phones-in-emulators-design.md`): a phone
  is an emulator and an instance at once. The window's snapshot has a Phones row (`EmulatorRow.phones()`, its
  configuration `—`, *Running* its phones connected) and a row per phone (`InstanceRow.phone()`), on every OS; the
  Accounts window lists phones too. A phone takes no setting, and nothing makes, clones, starts or stops one.
- **The Emulators and Instances tabs show phones** (2026-11-26): the Phones row's side panel offers *＋ Connect a
  phone…* in place of Configure and Apply. A phone's instance row says *Phone*, "connected · USB", "connected ·
  Wi-Fi" or "not connected", and `—` for its configuration; its inspector has *Accounts…* (the Accounts tab on the
  phones) and Apply, and no Start, Stop, Configure, rename, delete or clone. Start and Stop on several leave the
  phones out. The Configurations tab titles a phone's column by its name and shows its settings as `—`, not
  editable.
- **Accounts on a phone** (2026-11-26): the Accounts tab has a column per phone, ticked like any instance's, and
  Apply signs a connected phone in and out with the same sign-in bot, on the phone's own ADB address; a phone not
  connected fails its item with "Connect … first". The assistant's `setup` `configuration` says a phone as one: its
  name and connection, "every phone's" for what the phones' shared layer wants, and "not connected" in place of
  stopped.
- **Point at the game's window** (2026-11-26): *⌖ Point at the game's window*, on the Choose capture source window's
  Automatic tab and in *Which window is the game?*, hides Studio while you click the game's window (Esc cancels),
  then shows what you clicked to keep. Studio's own window is refused, a launcher's or an untitled one warned. KDE,
  X11, Windows and macOS (with Accessibility); not on GNOME Wayland.
- **A launch's window is told by what its launcher wrote in the game's process** (2026-11-26): on Linux, a window
  whose process carries the target's game (Steam's `SteamAppId`, Faugus's `FAUGUSID`, Lutris's `GAME_NAME`) goes
  right after one of the target's class and leaves no doubt, so a Lutris or Faugus game outside the launch's own
  processes is picked without asking. A Faugus target names its window class too, umu's `steam_app_<id>`. Both the
  run and ▶ Launch and pick read it. Two such windows (a pre-launcher beside the game) are still asked about, and one
  of a store's class is not taken for the launcher's. A run's launch also sets `BOTMAKER_LAUNCH=<its own id>` on what
  it starts, so a game that leaves the launch's processes (Wine's `start.exe` gone) still counts as the launch's own.
- **A run that cannot tell which window its launch opened is the game's asks you** (2026-11-25): when two or more
  new windows are left that only size tells apart (two Wine windows under Lutris), Studio opens *Which window is the
  game?*, a big still of the selected window beside a list of all of them, the run's guess selected. *Use this
  window* keeps it for the game on this PC and the run goes on with it at once; with no answer in 30 s the run takes
  its guess, says so, and keeps nothing, so the next run asks again. A Steam game's own window class, or the window
  the launched process owns, is never in doubt.

- **The Choose capture source window is reworked like the Game window** (2026-11-25): a top bar says what the bot
  reads, with ▶ Try to grab it now; tabs Automatic, Windows, Emulators & phones, Screens and Game VM (when the bot
  has one), opened on the tab of the current value; a strip under them shows the picked source bigger, how the next
  run finds it, its region (typed, drawn or whole) and Use. The Automatic tab says what Automatic reads for this
  bot's game and, for a desktop game, the window a run picked, with *Forget the pick* so the next run watches the
  launch again. A slot's pill reads `Automatic · picked <title>` once a run picked one. The Project default tile is
  gone: the Automatic tab writes `CaptureSource.automatic()`, which follows the project's source the same way.
- **The capture source is Automatic** (2026-11-25): a new bot's `captureSource()` is `CaptureSource.automatic()`,
  which reads where the game's launch target says: an emulator or phone app's instance (the one `instance()` deals,
  else the target's, else the one running; several running and none named stops the run, none running reads the
  whole desktop), a website's browser, and
  the whole desktop when nothing is launched. A `CaptureSource.desktop()` with a launch target counts as Automatic
  too, and picking an emulator app's target no longer rewrites it (nor a region of Automatic) to that device. A
  capture set by hand still wins. The trace says what was picked (`capture: Main, from the game's target`).
  A desktop game's window, once a run picks it, is kept by launch target in the SDK's values of this PC (`Runs.java`,
  `AutoPicks`), and the next run reads it without watching the launch. With none kept, the run picks it itself: it
  closes the game when it runs already (a game it cannot close stops the run, asking you to), launches it and reads
  the window the launch opened once it stayed the one for 3 s (one of the launched process's own first, never a
  launcher's library or login), a region of Automatic narrowed to it
  (`capture: window "Team Fortress 2" (class steam_app_440), the window its launch opened`). A kept window the running
  game no longer shows is forgotten and the launch watched again; no game window within the launch timeout stops the
  run, naming the new windows seen. Off the desktop (a private display, a game VM) nothing is watched.
- **Keep exploring judges an app's inputs before pressing them** (2026-11-25): given a goal, a run leaves each new
  input of an app to the Reader, which gives it a verdict the goal allows (a switch under "change no setting" is never
  pressed); without one, only what toggles waits. An input that was not there to press, or a field whose parameter
  holds nothing, is no longer noted as doing nothing: the empty parameter is a stop of yours. An app's press that shows
  another screen, a page the map lacks, or a swapped pane (a panel of its screen) is written as a way.
- **Keep exploring asks what a text field types** (2026-11-25): an app's text field mapped as a plain button is no
  longer tapped and judged as doing nothing. The run stops for the Cartographer, who says what it types; resume with
  ignore presses it as a button. `edit_map set_input` takes `typesParameter` (`Login::email`) and `secret` for a
  password, and the guards let a field that types a Secret press its password field.
- **Get an app finds a game by its name** (2026-11-25): the Emulators window's Get an app field takes a game's name
  too; once the typing pauses, Google Play's results (name and package) list under it, and picking one fills in its
  package. A package or a Play link works as before.
- **The Game window has tabs** (2026-11-25, spec `2026-11-25-game-window-design.md`): a top bar says what the bot
  plays, with a ▾ of its other targets to prefer or remove, and Launch; a line under it, only when the target's
  emulator would stop a launch, opens the Emulators window. Tabs Games, Android apps, Websites and Recent fill the
  window; a picked tile opens a strip under the grid with ▶ Try (starts it, writes nothing) and Use. The Games tab
  lists each game once whatever launchers have it, badged with its launcher, chips with counts filtering by
  launcher; a game two launchers list asks in the strip which one starts it. The emulator checks, the install row,
  the Google Play search and "This bot supports" left the window.
- **The Game window's Android apps tab** (2026-11-25): a chip per instance of this computer's emulator (Waydroid on
  Linux, LDPlayer on Windows) and per connected phone, each with a running dot, then + New instance… (the Emulators
  window) and System apps, which also lists the apps with no icon. A picked app's strip says where it starts: its
  first screen, a page from a list (the doors that land in it, then the activities it exports), or the page open
  on the device now, read again on ↻; a page no intent reaches turns the line red and Use off. After ▶ Try on a
  page a small frame shows where it landed. The tab only picks an app already on a device: its footer's "Get or
  delete apps: Emulators…" opens the Emulators window on the chip's instance, and ↻ reads the devices again.
- **An emulator's apps are the Emulators window's** (2026-11-25): the Instances tab's inspector has an Apps section
  for an Android instance or phone. Get an app… takes a package or a Google Play link, downloads it or takes an APK
  file, and installs it on the devices ticked in its Install on table (Android version, processor, the version on it
  now), the selected instances ticked; a stopped device is started for its install and stopped after. Downloaded
  apps… lists the library's files with their size and where the app is installed, Delete per row, and deletes the
  ones installed nowhere, all but the newest, or all; deleting a file never uninstalls an app.
- **A start page that no longer opens blocks the launch** (2026-11-25): an emulator app target whose page is gone
  is refused with what to pick again, in Studio's readiness check and in `launch_game`.
- **A launch target keeps its start page** (2026-11-25): `LaunchTarget.EmulatorApp` carries the page of
  `emu-app:…#<page>`; a run dealt another instance, and an instance renamed, keep it; a run brings the app back by
  opening that page again, when it fell behind another app or the explore loop asks for it.

- 🔭 A goal field beside ▶ Keep exploring on the Explore page (plan `2026-11-24-explore-drive-fixes` phase 7): type
  what to reach ("the Google sign-in page") and the run goes toward it with its crew; leave it empty for a run over
  the whole map, as before. The field opens on the bot's last goal, kept in the SDK's state folder of the bot
  (`explore-goal.txt`); Enter in it starts the run too. *Keep exploring* takes a `goal` argument for it, so the
  assistant's and the shell's start can give one as well.
- 🔭 A run toward a goal that runs out of presses asks the Reader first (plan `2026-11-24-explore-drive-fixes`
  phase 6): its STUCK stop goes to the Reader, which cuts the presses the frame shows toward the goal with
  `crop_pictures` on that screen, ranks them and resumes, so the run presses what the map lacked. A resume that added
  nothing is refused; a Reader with nothing to add ends without resuming and the stop is yours, as is a second stuck
  there before the run pressed anything. A run with no goal still hands its stuck to you.
- 🔭 Explore in tabs (plan `2026-11-24-explore-drive-fixes` phase 4): the bar, the goal line and one chip per agent
  of the crew (its name and state, a dot while it works) stay on top, and the rest is in four tabs. **Run** has the
  game's frame, drawn whole by width and height so a tall phone frame is no longer cropped, then the screen and its
  facts, with the waiting stop pinned above the feed. **Crew** lists each agent with its sessions, time and last line;
  the selected one's log shows as its worker writes it (thinking, said, called, answered, ended), following the
  newest session, with earlier sessions in a picker. **For you** holds the user's stops with Resume and Ignore, its
  count in the tab's title. **Summary** has the findings left open with their evidence, the goal's witness and the
  Mechanic's branches. Clicking a chip opens the Crew tab on that agent. The five agent cards are gone.
- Each explore worker's session is logged as it goes (plan `2026-11-24-explore-drive-fixes` phase 3; the Explore
  page shows it from phase 4): the Reader, the Evaluator (during the run and at its end) and the Mechanic run
  `claude -p --output-format stream-json --verbose`, and `explore/<run>/workers/<stop>.log` grows one event per line,
  whole lines only, a picture's data left out, each session of a stop starting on a line of its own even after a
  kill. `WorkerLog.read(log, from)` turns the whole lines from an offset into what a person reads (started,
  thinking, said, called, answered, ended with its error, and the client's own printing), at most 4 MB a call,
  leaving a half-written last line for the next read. `--output-format json` is gone.
- A wrong map goes back to the explore crew's Reader (plan `2026-11-24-explore-drive-fixes` phase 2): the Evaluator's
  `record_finding` `bad_map` names its `screen` while the run goes on and is journalled as `map_flagged` with the
  latest frame the run saved of that screen (none rather than another screen's), which becomes the Reader's stop
  `bad_map-N` (kind *Map is wrong*) beside the run, tried once and never parked; a second one for the same screen
  while the first waits adds none, and one the Reader redrew is no longer unresolved. The end's grading takes a
  `bad_map` without a screen and starts no Reader. The Reader's prompt for it redraws the screen's marks on
  that frame (cut a marker, `add_marker`, then `remove_marker` or `remove_text` of the wrong one), never renames or
  deletes a screen, and resumes nothing.
- The explore crew's Reader cuts pictures (plan `2026-11-24-explore-drive-fixes` phase 1): `explore`'s `apply_edit`
  takes `tool` `crop_pictures` beside `edit_map`, and the run's one writer carries every edit out on the stop's own
  saved frame, so a cut's box and an added text's box are that frame's pixels, never the live screen's, and the
  assistant's last screenshot is left alone (the frame goes with the work to the FX thread; a stop with no frame shows
  none; a cut of a saved frame is not checked against the live screen, which may have moved on). A Reader's ignore of
  a screen the map lacks, with no map edit written, is refused: the run would stop on the same screen again (the
  device drive's loop). Its prompt gives the order on an
  emulator (cut a marker, `new_screen` from the screen it was reached from, `add_marker`) and tells it never to call
  `explore` action `stop`, which ends the whole run.

- Goal runs replayed offline (`ExploreRegressionTest`, plan `2026-11-24-explore-agents` phase 9): Android Settings to a
  Google sign-in, to the hotspot screen and to the dark theme, each recorded under
  `src/test/resources/explore-goal-runs/<goal>/` as its screens, the text each frame reads and the Reader's and the
  Evaluator's answers, played by the real explore loop and Coordinator with fake workers. Each ends done with its
  witness within its press ceiling; a starved budget ends on its budget; a hung Reader, a silent Coordinator, a restart
  with edits queued, a done without a witness and a destructive press each have their test.
- 🔭 Explore shows the crew of a run given a goal (spec `2026-11-24-explore-agents-design`, layout A): a goal bar under
  the status line with the goal, the way the run came to where it is and how deep that is; one card per agent
  (Explorer, Reader, Evaluator, Coordinator, Mechanic) with its state, the stop it is on, a thumbnail of the frame it
  looks at, what it last wrote, its calls and its time, all read off the journal; and an agent chip and a thumbnail on
  each feed row. A run that waits says on whom and how long ago it last pressed (`last press 12 s ago · ⏸ waiting on
  Reader`), so a stall shows as a growing number. A run without a goal shows no cards and still waits on Claude.
- The Mechanic's lane commits nothing a session could plant to escape it: a git repository made inside the lane, a
  gitlink, or a `.gitignore` that un-ignores its desk or `.claude/` refuse the commit, which then says where the work
  was left.

- The explore crew's Mechanic (spec `2026-11-24-explore-agents-design`), for who develops the SDK: with
  `BOTMAKER_SDK_CHECKOUT` naming a checkout of it, a run given a goal on a `-SNAPSHOT` SDK hands a fault of Discover's
  own, a crash, or an SDK fault the Evaluator found to a Claude session, once each, one at a time, for 30 minutes at
  most, the run going on meanwhile (a fault that holds the run still waits on the reload). It works in a git worktree
  of its own, sandboxed with no network, no token and none of the home folder; what it leaves is committed on
  `explore/<run>/<stop>`, yours to merge. The *For you* list shows an SDK fault that was found, and the branch and note
  left for it.
- The explore crew's Evaluator (spec `2026-11-24-explore-agents-design`): in a run given a goal, with the user signed
  in to `claude`, a Sonnet session judges the run after 8 presses that found no new screen and ranked nothing better,
  at least every 25 presses, and once when the run ends. It reads the run through the explore tool's `progress` and
  writes through `record_finding` (a drift lowers by 3 every open press under its screen, a stuck ends the run, a
  wrong map or an SDK fault is recorded) and `propose_done` (the run checks the mark and answers whether it held).
  At the end it grades the map, and the run's journal closes with a summary of the findings left open.
- Discover takes a goal (spec `2026-11-24-explore-agents-design`): `goal`, in plain words, and optionally `goalScreen`,
  the screen whose reaching ends the run, plus `maxPresses`; the budget also counts the crew's agent sessions. A run
  toward a goal presses the frontier's best first, the presses the Reader ranked, wherever they are, walking there;
  an off-goal press keeps its low rank and comes later, a screen deeper than 6 presses from home is parked for later,
  and what is left is carried to the next run. A press that is risky, destructive, or named sign out, delete, reset,
  buy, pay or subscribe is never made unattended, in any run: it waits on the user. The goal counts as reached only by
  a code check, the goal's screen reached or a `done <mark>` whose picture or text the frame shows; a done with no
  witness is a finding and the run goes on. A goal not reached once nothing is left ends *Unreachable within the caps*,
  or *Stuck* on the presses waiting on the user.
- An explore run's journal holds the explore crew's records (spec `2026-11-24-explore-agents-design`): a stop leased to
  a role and released, the Coordinator's heartbeat, a finding (drift, stuck, wrong map, SDK fault, done without a
  witness), the goal reached with what checked it, a press ranked toward the goal and tagged safe, risky or
  destructive, and an edit applied, so none is applied twice; and *Unreachable within the caps*, an end of a run toward
  a goal. The Explore tab's feed lists leases taken back, findings and the goal reached. Nothing writes them yet: the
  crew's Coordinator and goal runs come next.
- Keep exploring and Discover runs are coordinated by the explore crew's Coordinator, the SDK's run companion in the
  core (it replaces the tree-answer watch). Each settled stop is leased to the Settler, written and resumed once, and
  the journal says so, so a restarted core does not write it again; a write that fails or outlives its lease is parked,
  never written twice. A worker's lease that runs out is taken back and tried again, up to 3 tries, then the stop is
  parked. The Coordinator writes a heartbeat a few times a minute, even while the Settler writes; a watchdog ends the run
  *Stuck: coordinator silent* when it stops, and a run whose journal says nothing for 20 minutes ends *Stuck: no
  progress*. No other worker is started yet, so other stops go on as before.
- The explore crew's worker runner: a stop leased to the Reader or the Mechanic starts one headless session of the
  user's own `claude`, signed in by claude.ai, killed when the lease runs out and released with how it ended. It runs
  lean (no settings, skills or built-in tools, only the bot's explore tools by a worker-only MCP config), always names
  its model and never takes an API key: the key and cloud-provider variables are taken out of its environment. Signed
  out, the workers' stops are parked so the run goes on.
- The Reader: an explore run given a goal hands each stop the map cannot answer to a Reader session, which looks at the
  stop's frame (`explore look`), names and writes what is missing (`explore apply_edit`, an `edit_map` call queued in
  the journal), ranks the screen's presses toward the goal and tags each safe, risky or destructive (`explore
  rank_presses`), then resumes the stop. The run presses the best first and never a risky or destructive press alone.
  Edits go through one writer, each id written once, also after a core restart. A run with no goal is answered as
  before.

### Changed

- **▶ Launch and pick no longer asks where to start the game** (2026-11-26): it starts it where the bot's *Run the
  game in* setting says, a private display by default, and on this desktop where that place is not available here;
  the dialog's status line says which, and why.
- **"Choose an emulator" is gone** (2026-11-25): the Game window's Android apps tab does what it did. An
  `@EmulatorName` slot (`Emulators.use("…")`) is a menu of this computer's instances and phones, with
  Emulators…; it no longer points the bot's launch target at an app. The Games tab's Google Play search went with
  it: Get an app, in the Emulators window's Instances tab, downloads an app.
- **`edit_map set_kind start` takes the screen's ways in off** (2026-11-25), in the same undo step, and says which:
  a launch target that now opens on a deeper page (Google's sign-in) makes that page the start screen, and the
  screens that led to it can then be deleted. It refused before, and a screen's only way in could not be taken off.
- Built against botmaker-shared 0.12.0 (was 0.10.1).
- Built against botmaker-session 0.10.0 (was 0.9.1).
- Built against botmaker-plugin-host 0.15.0 (was 0.14.2).
- Built against botmaker-plugin-basics 0.13.0 (was 0.11.2).
- Built against botmaker-plugin-parent 0.8.0.
- Built against botmaker-java 0.5.0 (was 0.4.2).

### Fixed

- `edit_plan` `press` writes the new action into the screen's class (2026-11-29): it answered "presses …, serving
  Goals.…" and wrote nothing, since the screen's diff of parts passes actions by; `ScreenMapRead.addAction` declares it.
  The Screens set's fields are `ScreenField`s, a new sealed `api.screens` type over `ScreenPart` and `Do`, so the host
  takes an action as it takes a button. The action is written by reference, `Do.press(accept).serves(Goals.X)`: a goal
  spelled out in full is another goal, which the plan run never served. Pressing again under an action's name rewrites
  it instead of refusing.
- A field that clears is emptied on an emulator too (2026-11-29): with no select-all there, a run typed after what the
  field held (GoogleSignIn's email typed twice); it deletes it first now, by `AdbDevice.clearField`.
- A secret field on an emulator is typed (2026-11-29): Android grants one screen reader at a time, and the run's own
  held it, so BotMaker's door could not check that a password field had the focus and refused. The run lets its
  reader go before the door types.
- A key a run presses on an emulator goes to the emulator, over adb (2026-11-29): it went to the desktop's focused
  window, so Enter after a password landed in whatever window you were using. A key Android has no code for is
  refused.
- A field typing a parameter that is refused says why in the run's trace, instead of only that its press failed.
- A survey, a picture match or a text read after **Reload plugins** no longer fails with `UnsatisfiedLinkError`
  (2026-11-28): `FrameShift`, `TemplateCache` and `OcrPreprocessor` load OpenCV themselves, since the reloaded
  plugin's class loader starts with it unloaded.
- Remote Pilot never shows your screen in place of the game (2026-11-26): when the game's window is closed or the
  emulator cannot be reached, the phone gets no picture and no input, and is sent the reason. The whole screen
  is shown only when the capture source is the desktop or a monitor, or no game is launched.
- A Tailscale Funnel that Remote Pilot turned on no longer outlives Studio (2026-11-26): it is turned off when
  Studio exits, and one left by a crash is turned off at the next start.
- Cancelling Remote Pilot while it starts, or leaving the project, now closes the server and the tunnel
  (2026-11-26). A quick tunnel that stops by itself is reported. The status line no longer shows the pairing token.
- Remote Pilot's touch input (2026-11-26): a drag belongs to the phone that started it and is released when that
  phone leaves, turns Interact off or goes quiet for 30 s; a second press is ignored. A tap on a covered game
  window raises it first, and says so when it cannot. Watching no longer switches the computer to real-cursor input.
- Remote Pilot's stream (2026-11-26): one stalled phone no longer holds up the others, an unchanged picture is not
  sent again, a stopped emulator is not searched for on every frame, and H.264 keeps up better on a slow link. The
  phone sees a run that was already going or paused, and why a pause failed.
- The Game window's Android apps tab tells two products' instances of one name apart (2026-11-26): a device is
  known by its product and ADB address, no longer by its name alone.
- The Game window's Android apps tab no longer stays on "Looking for Android devices…" (2026-11-26): it lists the
  devices and the apps last seen on them at once (`AndroidDevices.listed`), then asks each running device for its
  apps in the background (`refreshed`) and shows its tiles again when it answers. Before, every new app's APK was
  read over ADB, one connection each, before anything showed: minutes on a phone over USB.
- The Remote Pilot's screen frames no longer ask KDE's screen-share portal (2026-11-26): on Wayland they are cut
  from shared's screenshot-program grab (`ScreenCapture.captureRegion`) instead of the AWT Robot's.
- An automatic capture picks a PC game's own window (2026-11-25): a Steam game's `steam_app_<appid>` window ranks
  first, in a run's watch of its launch and in ▶ Launch and pick. Proton's untitled `steam_proton` window is never
  picked, and a window that renames itself is waited on again under its new name. Balatro's launch had picked
  Proton's placeholder, which then read Honkai: Star Rail.
- A launcher's window is told by its class too (2026-11-25), so Epic's or Battle.net's under Wine, and Ubisoft
  Connect's or Battle.net's on Windows, is never picked as the game it launches.
- A Steam game that ran though BotMaker did not see it is no longer a run's NoWindow (2026-11-25): its launch only
  brings the game to the front, and the run picks the game's open `steam_app_<appid>` window, saying it was
  refocused. ▶ Try on a desktop game whose window no run picked yet says it reads the whole desktop.
- On an Android emulator a popup or a dialog that has the focus over the page (read from `dumpsys window`) is
  closed by Android's own Back, sent as a key event, when the map has no close button: a run left on Settings'
  search page under its open overflow menu had no way out and stopped STUCK. On a page Back is never pressed: on
  Settings' first page it sent the whole app behind the launcher, and a two-pane app gives no way to tell that page
  beforehand. Keep exploring now brings an Android app back in front at once when a press left it for the launcher
  or another app, says so once, and goes on: the Reader had mapped the launcher as a screen. A stop's
  elements now open with the window in focus over the page when there is one ("PopupWindow:… has focus over the
  page: the tree holds only it; Android's Back closes it"), so the Reader and the Evaluator know the page under it
  is not in the tree. Desktop games and websites still press no key.
- A press the Reader ranks by the words it shows ("Passwords & accounts") reaches the input the map names by its
  field (`passwordsAccounts`): a goal run presses its best tree input first, and one the Reader tagged risky or
  destructive is never pressed unattended. Before, the words matched no input, so the best was dropped as gone and a
  risky one (*Pair new device*) was pressed like any other. A rank by a picture's name (`add_account_button`) reaches
  the one row whose field or words read the same, spelling and a trailing *button*/*title* aside (`addAccount`).
- Keep exploring no longer walks to and fro without a word: a walk that came back where it began is not walked again
  until the map changes, so a run with nowhere it can reach stops stuck instead (a live run spent 12 minutes on
  Settings' search page walking toward screens it never reached).
- Keep exploring maps every row of an app's list: a row a person taps whose words are its children's (each row of
  Android's Settings: a clickable layout with no id, label or text of its own) is an input found by the first text it
  holds (`holding`), as the element picker finds it. Only the parts with a clue of their own were mapped before, so
  Settings' home kept its search bar alone and every run stopped stuck there.
- A walk of an explore run never goes through a press nobody watching may make (sign out, delete, buy, or one waiting
  on you): such a way is left out of its path and of the screens it walks to, and a screen only such a press reaches is
  left for you instead of stopping the run.
- Keep exploring no longer stops on a package under the app's own: `com.android.settings.intelligence`, the Settings
  app's search, is the app `com.android.settings`, not another window in front of it. An unrelated app, and a name that
  only starts with the app's letters, still stop it.
- A Keep exploring or Discover run killed from outside (the JVM, Studio quit, a core restart) is ended in its journal
  (*Crashed or stopped from Studio*) by the run's companion once the run's process is gone; before, `status` said it
  still ran and `wait` blocked to its timeout.
- Keep exploring no longer idles when nothing is left to press: after a few rounds with nothing pressable, a run whose
  map is built ends (*Done: nothing left to try*), and one with a screen still open stops at once on it, naming what is
  open, instead of sitting silent for 15 minutes. A way waiting for its condition still waits.
- A screen is never given the name of the class it extends, by any way it is named. A screen called *Screen* is
  `Page` (constant `PAGE`), and a name the `Screens` file imports or `java.lang` holds (`Mark`, `Object`) keeps a
  `Screen` suffix (`ScreenClassNames`); before, only Discover's naming of an untitled page knew it, and Claude's
  *new screen* and *rename* wrote `Screen extends Screen`, which does not compile.
- Keep exploring writes the inputs a known screen's tree shows and no mapped input finds, with the guard's verdict, the
  first time the run reaches it; before, a screen the map held with few or no inputs counted as done and the rest of
  the page was never mapped. A run that has nothing to press on a screen says why once, with each input's status, and
  a screen that did not change between two looks is not read by OCR again.

## [1.12.2] — 2026-11-24

### Added

- The Emulators window's Show opens a scrcpy window scaled to fit the desktop for Waydroid, which has no window of its
  own in its private gamescope, when scrcpy is installed: audio off, `adb connect` first, the instance keeps its size,
  and a scrcpy that stops at once says why. Studio's own "live screen" window no longer counts as the instance's.

### Removed

- The elements deprecated two releases ago, with their migration rules: `@GameState`, `@ReadOn`, `@StaleAfter`
  and `@Assumed` (a fact is a method of a `@Facts` group, fed by a screen's `Readout.into(…).staleAfter(…)`);
  an input's `leaves()`, `sometimes()`, `comesAndGoes()` and `lock()`, a button's `submits()`, `clears()`,
  `text()` and `typedByBody()`, a tree's `notches()` (use `leaving()`, `occasional()`, `isOccasional()`,
  `locked()`, `submitting()`, `clearing()`, `types()`, `isTyped()`, `wheel()`); `OcrOptions`' `withX(…)` (use `x(…)`);
  `State.BADGE`, `LOCKED`, `DONE` and `BUSY` and `Pressed.Result.LOCKED`, `FINISHED` and `BUSY` (a bot's own
  `States` and `Result.BLOCKED`). A bot that skipped the release that deprecated them has its uses repaired
  by Studio's upgrade like any code that no longer compiles; a group still marked `@GameState` loses the mark and
  must be marked `@Facts` again by hand.

### Changed

- Built against botmaker-studio-api 0.20.0 (was 0.19.1).
- Built against botmaker-plugin-toolkit 0.17.2 (was 0.17.1).
- Built against botmaker-plugin-host 0.14.2 (was 0.14.1).
- Built against botmaker-plugin-basics 0.11.2 (was 0.11.1).
- Built against botmaker-java 0.4.2 (was 0.4.1).

## [1.12.1] — 2026-11-22

### Added

- The map says its traps: a screen a run reaches from the game's home and that no way leads back home from is a
  line in `read_map` and the map report (`<Screen>: no way leads back to <Home> from it, …`). A popup, and a
  screen the game leaves on its own, is never one.
- A website's screen shot is its whole page, below the viewport too: Explore takes it once a run per screen and
  replaces a shot of the viewport alone, and the map no longer says a page's taller shot is off the bot's size.
- Exploring a website with the browser shown (`botmaker.web.show`): each page's inputs are outlined in blue with
  their names when the run first presses on it, then the part it presses in red, so someone watching (or a recording)
  sees what the run found and what it tries. The outlines come off before the press and every read.
- A walk on a website opens a page two presses away or more by its address, its screen's first example, in one
  load through the guard; one press away is still pressed, and a dialog, which has no address, is pressed to. Once a
  walk per page: an address that shows another screen is walked from there.
- A run on a website records its tab: the video is `recording/raw.webm` in the run's folder once the browser closes,
  a browser started again in the same run `raw-2.webm` and on (`WebSource.Options.recordTo`, asked when the browser
  starts).
- An element whose saved picture is flat (one colour and its grain: cut before its section showed) is pictured
  again when Explore reaches its screen, once a run, and Studio writes the new picture over the flat one. A walk on
  a website says each page it opens by its address.

### Fixed

- The Emulators and Accounts windows list the emulator that runs on this computer: LDPlayer on Windows, Waydroid on
  Linux (they listed LDPlayer alone everywhere, so a Linux PC saw a product it cannot run and not its Waydroid).
- The Screens window no longer stalls while its cards read a website's whole-page shots: each card's thumb is read
  on its own thread (1.2 s for NunuSite's 18 pages). Zooming a screen's shot no longer reads it again at each notch
  of the wheel (110–170 ms for a website's 1440 × 6000 page): the last shot read whole is kept.

### Changed

- The screen map's paths are searched by JGraphT (`internal.screens.MapGraph`): the same routes, the way back ruled
  on by the walk's whole path rather than by the step that first reached a screen, and exploring picks the nearest
  screen not done from one search instead of one per screen. A screen's presence (always there, at times, locked),
  the screens that follow one on its own and the screens one is reached through are read off the same graphs, a
  map's presences worked out once.
- The map check walks each turn the untried way nearest where the game is, and of two as near the one to a screen
  not reached yet, so it finishes the ways around one screen before it travels back home for the next.
- Exploring a website runs in Playwright's Chromium, downloaded once under the cache on first use; a run whose
  download fails stops with that said, instead of looking for a Chromium of its own.
- Built against botmaker-shared 0.10.1 (was 0.10.0).
- Built against botmaker-session 0.9.1 (was 0.9.0).
- Built against botmaker-studio-api 0.19.1 (was 0.19.0).
- Built against botmaker-plugin-toolkit 0.17.1 (was 0.17.0).
- Built against botmaker-plugin-host 0.14.1 (was 0.14.0).
- Built against botmaker-plugin-basics 0.11.1 (was 0.11.0).
- Built against botmaker-java 0.4.1 (was 0.4.0).

### Fixed

- A website's screen is drawn on the Screens tab at the board's width and scrolled down its whole page, no longer
  shrunk to a sliver to show whole. The board's wheel scrolls; Ctrl+wheel zooms.
- A website's link shown twice alike, in its bar and its footer, is boxed on a screen's shot once each: the footer's,
  `Element.index(1)`, at the page's second match in reading order, no longer on the bar's beside it.
- A dialog of a website is found over every page, not only the ones it was first opened from: a page told by its
  address alone still is at it under the dialog, so a walk took the page for where it was. nunu.ai's Book a Demo,
  opened from Case Studies, was written again as a second screen.
- Exploring a website: a press is no longer marked failed for a console error about a request the page made on its
  own (a fetch CORS refused, a resource that did not load). On nunu.ai every link was marked failed by the sign-in
  prefetch's CORS error.
- Exploring a website: an exit to a sign-in page drops the one-visit part of its address (an OAuth `state`,
  `nonce`, `code_challenge`), so a note no longer carries a token that differs on every press.
- Exploring a website: a press that changes many parts (a select's list opened hides the whole page) says the
  first eight and counts the rest, instead of naming every part.
- A screen named in camel case with a one-letter word or an acronym gets its words apart: `BookADemo` is
  `BOOK_A_DEMO`, not `BOOK_ADEMO`. Only new screens and pictures are named so; rename an old one in 🗺 Screens.
- 🗺 Screens: the first card dragged no longer pins every screen a collapsed layout put on one corner there, which
  stacked them for good and left the map showing a handful of screens. A map already stacked so: ⋯ ▸ Tidy. Screens
  added after the map was pinned now come beside it rather than far off (toolkit `Placement.beside`).
- 🗺 Screens: ⋯ ▸ Tidy, and a drag of many cards, read the map once rather than once per card: Tidy on a 63-screen
  map took half a minute with Studio frozen, now a moment.
- 🗺 Screens: ⋯ ▸ Tidy, a drag of many cards and the verdicts set at once send their writes to Studio in one go
  (`History.together`), made as one ↶ step or none: one Studio refuses leaves the map as it was and says why. A
  screen gone or written by hand is still skipped, the others written. Moving markers to parts and naming old shots
  still write each screen on its own, so one refused holds no other back.
  Tidy on a 63-screen map now holds Studio 2.4 s, down from 4.3 s (3.4 s the first time).

## [1.12.0] — 2026-11-21

### Added

- **A goal can apply only at times, and is a condition.** `Goal.of(…).when(condition)` and
  `Goal.done(…).when(condition)`: while the condition says no, the plan skips the goal as it does one met, and an
  action that needs it does not wait on it; an unknown answer still applies. The Goals view says *does not apply
  now*. A `Goal` is now a `Condition` answering its own check, so goals combine with `Condition.all`/`any` and can
  be named in any `.when(…)`, where they are only checked, never worked towards (`Do.needs(Goal…)` still is).

- **A Keep exploring resume compiles only when the bot changed.** A resume that finds the bot's sources and
  resources as the running generation was compiled from goes on with that generation, and a resume with `ignore`
  reloads nothing at all. Each new generation closes the one before it, so a long run's reloads no longer keep
  every old class folder open. Claude can no longer resume or fault a stop that is the user's: `wait` passes over
  it and says the run waits on the user, who answers it from the Explore tab. Inside, `ExploreLoop` hands what to
  press next, each screen's clock, a fault's replay and the waits on stops to four classes of their own, and
  Keep exploring and Discover start through one entry.
- **Each stop of Keep exploring says who takes it.** A stop's line in the journal carries its `role`: the
  Cartographer (what the map lacks), the Mechanic (Discover's own fault or a crash), the user (a guard, a stuck
  run) or the settler (answered by itself). `botmaker_sdk_explore` `wait` takes a `role`, so a session waits on its
  own stops only, and its new `ask` action hands a stop to the user with one line of what they decide: the run
  parks it at once (the journal's `park <id>` command) and goes on. The Explore tab lists those stops under
  *For you*, each with Resume and Ignore. The umbrella's `tools/explore-watch.sh` drives such a run headless, a
  fresh Claude session per ten stops.
- **A screen is done by one rule, and exploring finishes the screen it is on first.** Each input of a screen is
  now linked, stays, not pressed (never, spends, locked), failed or untried, and a screen is done once none is
  failed or untried. A screen of pictures is done only once it is also marked all cut: `Setup.allCut()` in
  the bot, or `allCut` on `write_notes`. Popups and the start screen need no such mark. An input now keeps why its
  last press did not take (`failed("…")`), and a press that takes clears it. After the screen it is on, Discovery
  goes to the nearest unfinished screen, by the cost of the way there, instead of the shallowest. Ties keep the
  old breadth-first order.
- **Keep exploring reads what is left from the map.** A run presses a screen's inputs before it takes the
  screen's ways out, so it finishes a screen before it leaves. A run restarted on a screen goes on with that
  screen. A press that fails is written on the input as `failed("…")`. The next run presses it once more, and a
  second failure stops the run with the new *Failed input* stop, so Claude gives it a verdict or fixes how it is
  pressed. A screen read from a page's tree is written all cut unless part of it scrolls. Old `field: Fails:`
  note lines are no longer read.
- **Claude and 🗺 Screens name the same next screen as the run.** While Keep exploring runs, read_map, read_guide
  and ▶▶ name the next screen to explore from the screen the run is on. read_map gives each input its status
  (`linked`, `stays`, `not_pressed`, `failed`, `untried`). A screen card counts the inputs left (untried or
  failed) and shows *✓ done* only once the screen is all cut with nothing left. A picture screen with nothing
  left that does not say `.allCut()` shows *not all cut* and is owed until it does.
- **A screen's time budget fits what it holds.** Keep exploring no longer sets aside every screen after a fixed two
  minutes. A screen gets the time its presses take: those it made and those left on it, at the run's own measured
  time per press, never under two minutes nor over fifteen. A page of 18 inputs at 12.6 s a press gets about 3m47s
  and is built in one go instead of being set aside on every run. A low-yield stop now names the ways and inputs
  still left on its screen.
- **The Screens map never lays a card over another.** After a card was moved by hand, every card was pinned
  where it stood, and a screen found later was laid out as if the pinned cards were not there, often on top of
  one; a pinned card that grew (more pictures) covered the card under it. Now a card the layout puts on another
  moves to the nearest free place beside it, pinned cards move only when two of them meet, and a card dropped on
  another stays where it was dropped while the other gives way. Every layout mode.
- **A stop carries what is on screen.** A Keep exploring stop now holds the app's elements as the tree reads them (at
  most 40, the tappable ones said so) and what the stop's screen's readouts show, by the fact each feeds. Claude's
  `explore wait` lists both under *Elements* and *Facts*, so it no longer needs a `describe` or `list_elements` call
  to see the screen. Both are read only when the run stops, never each round. A game window, which has no tree,
  carries its readouts alone.
- **A way whose button is not on screen now is tried again later.** Keep exploring no longer gives up on a way the
  first time its button is missing. It skips the way, and looks for it again once the run has left the screen and
  come back, pressing it if it shows. Missing a second time, it is left untried for the next run. A screen the run
  has nowhere to leave for gives up on such a way at once rather than waiting on it, and no walk goes through a
  way that is missing on the current screen.
- **Every explore stop now ends.** The start-of-run list of inputs with no verdict is parked like any other stop
  nobody answers, and the guard still presses no such input. A window that stays in front of the game for the stuck
  time (15 min) ends the run as *Stuck* instead of waiting forever; nothing is pressed into that window. A server
  error page (a 431, a 494, a 404) met twice after the same way or input is now a stop of its own, *Error page*,
  instead of a silent recovery each time.

- Each Keep exploring or Discover run keeps its own explore journal, `explore/<runId>/`, and `explore/runs.json`
  lists the runs oldest first. A restart on a rebuilt SDK goes on in its run's journal, and a new run takes over
  the stops the last one parked. Before this, one journal served every run of the bot and grew without end. The
  `explore` tool's `wait` and `status` take a run id (blank: the latest run), and `status` names the run. The
  Explore view, the tool and the run companion read only the lines added since their last read. A journal from
  before this change is not read.
- What Keep exploring or Discover settled that the bot refused to take is a stop of its own, *Settled, not written*
  (`unwritten`): it says each line left out and why, and what was settled, for Claude to write or fix. It used to be a
  Discover fault in dev mode, held until the SDK was reloaded.
- What Keep exploring and Discover settle is written by the SDK's run companion (`TreeAnswerWatch`), which the core
  starts with each such run and stops at its end. It no longer runs in every process that opened the project, behind
  a file lock, with a timer of its own.
- Explore commands queue (`explore/commands.jsonl`): two sent close together, such as the settled stop's resume and
  Claude's, are both taken, in order; the single `command` file kept only the last. A run drops what a run before it
  left.
- 🧩 Elements' tree rows have a ⋯ menu: Rename… renames the element's constant and every use by binding, and Delete
  removes it with its shot, refused while an input or a step still names it.
- A dialog or menu Discover finds is one screen over any page, told by its own marks with no route: a site's Book a
  Demo opened from Home, Pricing and Enterprise is mapped once, not once per page. One its marks cannot tell keeps the
  route.

- Keep exploring times each screen on its own clock, the time the run spent on it, and says it built once every
  element has its picture and every way and input is tried and has a verdict, or what is still open when it leaves it
  (`built` and `building` in the journal). The explore tool's `status` and `wait` end with how far the map is built
  (`map: 4 built (median 1m40s), 2 open: PRICING 3m12s (9 untried)`), and the Explore tab lists both. A screen is
  open too while a way out of it waits on its condition, while a missing-fact or missing-condition stop on it is
  parked, and, in a run that plays a plan, while an input on it spends a fact with no action of the plan's goals
  pressing it. A screen whose clock runs past its budget unbuilt, 2 minutes (`ExploreLoop.Settings.screenBudget`),
  is set aside (`set_aside` in the journal, "set aside" in `status`): the run walks to the nearest other open screen
  and comes back to it once no other is open. Back and still unbuilt after a second budget, it stops as **Low yield**
  (`low_yield`), which says what is open and where its clock went: pressing, settling, walking, waiting on Claude. A
  resume gives the screen a fresh clock; a resume with ignore leaves it as it is for the run. A parked one holds
  nothing open.

- Dev discovery, for whoever edits the SDK: on a `-SNAPSHOT` SDK, *Keep exploring* holds a **Discover fault** (🛠 in
  🔭 Explore), a stop that is Discover's own mistake rather than the site's, until the SDK is fixed; it is never
  parked. Claude calls an open stop one with `explore fault`; `resume` on a fault is refused, `resume ignore` drops
  it. A run on a released SDK never raises one.
- A run holding a Discover fault writes its memory beside the journal (`resume.json`: the fault, the screens seen,
  what it pressed). *Keep exploring* started while that file lies there goes on as the same run (↻ in 🔭 Explore):
  it walks to the fault's screen and replays its place. Passing it says the fault is fixed; meeting the same stop
  holds it again, marked "the fix did not take". A fault whose screen the fix removed is said, and the run explores
  on. The file is run data, in no version, publish or `.bmk`, and a `resume ignore` deletes it.
- `explore reload_sdk <fault>`: once the SDK's fix is installed, the host stops *Keep exploring*, reloads the plugins
  at the rebuilt `-SNAPSHOT` and starts the run again, which replays the held fault; `explore wait` answers the
  replay. Refused on a plain stop, and with the host's words when the new build does not load (the run then stays
  held).
- The run raises a Discover fault itself in three cases. First, it settled answers that the bot's writer left out,
  each listed with its reason. Second, it settled a place, and the place came back unchanged after the write.
  Third, its own code threw, rather than the bot's. On a released SDK, the first case is a plain stop that lists
  what was left out. Before, those answers were lost, with only a line in the log. The other two cases stay the
  stops they were. A settled stop is also written in full now: one value that does not write is listed, and the
  rest are still written.
- The Game window's target field takes a website's address as it is (`https://nunu.ai`), and its hint says so; it
  used to take only `web:https://nunu.ai`, which nothing on screen named.
- `Element.ofRole(Role.LINK).index(24)`: a website's element nothing names, an icon link or a field with no label,
  told apart by its index. Discover wrote no settled stop holding one before, since one value it cannot write drops
  the whole stop.
- 🔭 Explore shows a website run's page as the run last looked at it (`page.png` in the explore journal): the run's
  browser is its own, so the game capture showed the desktop instead.

- `api.screens.Field`: a check of what a text field holds now, read from the screen's tree when it is asked, the rule
  a form keeps: `.when(Condition.all(Field.valid(() -> Screens.SIGN_UP.email, Field.Kind.EMAIL),
  Field.atLeast(() -> Screens.SIGN_UP.password, 8)))`, each field named lazily as screens name each other. `filled`,
  `valid` (an email, a URL or a number, as a browser judges one), `holds` and `lacks` a text, `atLeast` some
  characters, `inRange` of numbers. Unknown where the text cannot be read: an input found by a picture, a target with
  no tree, an element not found exactly once.
- *Discover* on a website tries each screen's forms once, typing samples through the guard and never submitting, and
  writes what the tries showed into the bot: the submit a rule enables gets it as its `.when(…)` of `Field` checks,
  and a field's message is a note on that field. A rule no check says whole (a phone number's validity, a field the
  screen has no input for) is a note on its submit instead, never a weaker rule.
- *Discover*, the SDK's run that maps a game or a website into the bot: *Keep exploring* within a budget
  (`minutes`, `maxPages`), its browser shown with `show`. Given a website's `url` on a bot with no launch target,
  the run opens it at once and the website becomes the bot's launch target with the first stop it settles, so a
  blank bot ends with its game and its map: `run_bot entry=Discover` with its `url`, or its toolbar button. On a bot
  that has a target, the url is left out, and the shell reaches it too: `botmaker tool sdk discover --project <dir>`.
- *Keep exploring* answers its own stops on a game with a tree (a website, an emulator): a page no screen matches
  is written into the bot as a new screen, with its marking parts and its inputs, each refused by the guard marked
  never; a sibling page of one template widens its screen's route; an input that is no way is pressed once and what
  it did becomes a note on its screen, or a way when it opens a page or a dialog. The run hands these to the plugin
  as a *Settled* stop, which the open project writes in one undo step and resumes, so Claude is waited on only for
  what the tree cannot say. A website's first page is waited on 5 s, not 60.
- What a screen's tree settles, ready for *Keep exploring* to answer its own stops (web discovery 6a, not wired
  yet): `internal/explore/tree` finds a page's or an app's inputs as a tester does (role and name, id, text, index),
  tells a website's overlay (an open dialog, a menu, the selected tab), guesses a route's `{slug}` from sibling pages
  of one template, judges a press's effect (goes to, opens, changes, shows an error, nothing, fails, leaves the
  site) and types the answer: a screen, an input with its verdict, a way or a note.
- *Keep exploring* takes `minutes` and `maxScreens`, and *Explore map* `minutes`, all optional, when the assistant
  (`run_bot` with `entry` and `args`) or the shell starts it: Keep exploring ends once either is spent (`minutes`
  wins over `botmaker.explore.hours`), and Explore map's walk gets that time instead of 30 min. Started from 🗺
  Screens ▸ 🔭 Explore, they take none, as before.

- `Secret` (`api.secrets`), a parameter's type for any bot: `Secret.of("farm password")` names a secret this PC
  keeps, never its value, and a pool deals one to each of several runs (inside a record with what goes with it). Its
  pill lists the secrets this PC keeps, each with its kind (password, or an authenticator whose current code is
  typed) and a warning when this PC's credential store lacks its value; *Add secret…* keeps a new one: its value in
  the credential store, its name and kind in `Secrets.java` among the SDK's values of this PC.
- A field types a parameter: `Button.typesParameter(Login::email)` types the value this run was dealt, and
  `Button.typesSecret(Login::password)` has BotMaker type the named secret, the run never holding its value. A field
  with no value dealt is not pressed: the walk ends NOT_NOW and Discovery leaves its way untried.
- A parameter's part by its record's method: `Login::email` reads the email of the bot's one `Login` parameter; none
  or two parameters of that record are refused with words, and a part is never set alone.
- `Params.when(Login::code).isSet()`, a condition holding while a parameter's value is not blank.
- The sign-in door: the SDK plugin opens one loopback door per process, until it exits, found by any run through
  `signin-door.json` in the cache folder (owner-only), and types a `typesSecret` field's secret on the run's emulator instance — a password as
  kept, an authenticator's current code. It refuses, with words, a secret this PC doesn't keep, an instance not
  running here, and a password into a focused field that isn't a password field; no answer or log line holds a
  value. A way through a secret field no door would type is
  left untried, and a refused field ends the walk NOT_NOW, not as a missing or greyed-out button. A connection is
  given 10 s in all to send its line, so one trickling a byte at a time holds the door no longer than a quiet one.
- A screen's marks for what the bot cannot answer: `Setup.needsYou(NeedsYou.PHONE)` tells BotMaker once and waits,
  pressing nothing and never counted stuck, until the game shows another screen; `Setup.refuses(Refusal.WRONG_PASSWORD)`
  tells BotMaker and stops the run with the reason's words. Both are acted on before a plan weighs its goals.
- `Accounts.signedIn(Login::email)`, a condition for a goal: whether the run's emulator instance holds that Google
  account, as the sign-in door reads it off the device; unknown when no door, instance or address is there.
- A website as a launch target, `web:<url>` (web discovery phase 3). The run opens it in BotMaker's own headless
  Chromium, under the read-only guard: it never leaves the site, never writes, follows `robots.txt`, and keeps a
  pace and a budget. A cookie banner is refused, and a banner that cannot be refused stops the run. A screen map
  walks a site as it walks a game: a screen is a page, `Setup.route("/case-studies/{slug}")` tells it by its
  address, and `Setup.examples(…)` keeps up to 3 pages a walk opens by address when no mapped way leads there.
  `Element.byRole(Role.LINK, Words.of("Pricing"))` finds an element by its accessible role. A press on a website
  that the guard refuses is said and not done; a drag that moves and a key with a modifier are not done on a
  website.
- A page Discover settled off the tree hangs under the first page that links to it, and a link back there is its
  way back. A link back from a page with no way in but extra ones was skipped, so the stop came back as "the fix
  did not take".

### Removed

- **Exploring no longer plays the bot's plan between screens, and no longer stops for a missing fact.** The
  *Missing fact* stop stays for a plan run.

### Deprecated

- `SignIn.typeEmail`, `typePassword`, `typeCode`, `signedIn()`, `needsYou` and `refused`: a screen map's
  `typesParameter`, `typesSecret`, `needsYou`, `refuses` and `Accounts.signedIn` do it. They go in the next release.

### Changed

- Run claims: the offer to create more instances counts this PC's room by what it can commit (shared's
  `MemoryBudget`), so low free physical memory no longer hides it.
- Emulators window: an account marked "−" on a stopped instance is signed out by Apply. The Apply dialog, the
  inspector's pending line and the Accounts tab's count say "if it is on it" for such a sign-out.
- Every file states its license and copyright by REUSE (`REUSE.toml`, `LICENSES/`), every Java source starts with
  its SPDX header (the sample bot and other test resources excepted), and the `reuse` workflow checks both on each
  push.
- Licensed under PolyForm Noncommercial 1.0.0, copyright LiQiyeDev: free for any noncommercial use, commercial use
  needs a license from LiQiyeDev. Releases up to v1.11.0 stay CC0 1.0.
- Discover: a website's page with nothing open over it becomes a screen named and told by its route alone, never by
  its headings, so a page whose headline changes (a hero that cycles it) no longer turns into a new screen at each
  headline. A dialog or a menu over a page is still told by itself.
- Discover on a website: a press that brings another page or opens an overlay is a way even when the guard blocked a
  write beside it (the site's own telemetry, `POST /monitoring`), so 🗺 Screens links the pages it found. A page's
  numbers raise no missing-fact stop. Each new screen gets the frame it was found on as its shot, and each new input
  a picture Chromium renders of it, below the fold too, as its element's shot. A screen the map already holds is
  pictured the same way when the run reaches it, for whatever it lacks: a map made before fills itself in. An input
  a note says fails is pressed again once a run, and what it does now replaces that note.
- Built against botmaker-shared 0.10.0 (was 0.9.0).
- Built against botmaker-session 0.9.0 (was 0.8.0).
- Built against botmaker-studio-api 0.19.0 (was 0.18.0).
- Built against botmaker-plugin-toolkit 0.17.0 (was 0.16.0).
- Built against botmaker-plugin-host 0.14.0 (was 0.13.0).
- Built against botmaker-plugin-basics 0.11.0 (was 0.10.0).
- Built against botmaker-java 0.4.0 (was 0.3.0).

### Fixed

- A restart of Keep exploring or Discover is the same run: after a dev reload or a crash, the entry, handed no
  arguments, takes the budget, url and window it was started with from `resume.json`, so a 10-minute Discover
  restarts with its 10 minutes on its url, not until stopped. Each restart gets the whole budget again.
- Keep exploring proves a crash fixed only by pressing the way or input that threw again: a crash's place names it
  (`SHOP.buy:IllegalStateException`), its replay or resume frees it to be pressed, and a round elsewhere no longer
  says it fixed. A replay another stop set aside first is said (`replay_lost` in the journal) and its `resume.json`
  deleted, so the next start does not replay it.
- Keep exploring presses a way whose condition is unknown, one behind a fact not read yet, as the map does: an
  unknown never closes a way. Only a condition that says no leaves the screen waiting on it.
- Keep exploring takes a way back that returned where the game came from as arrived: a dialog's close, opened from
  another of its ways in, no longer stops as a wrong arrival at its first parent.
- Keep exploring judges a page's link by the words around its own node: a tree element's button was never boxed, so
  every footer link of a pricing page was refused for a `$` elsewhere on it.
- Keep exploring guards a tree input that is no way like a way: another app in front stops the run before the press,
  and a password field or a price beside it refuses it. A press whose place is unknown is judged by no text, not the
  whole screen's, and a refused place is said once a run.
- The explore tool's `fault` on a stop the run went on from before it read the command answers at once, naming the
  open stops, instead of waiting its whole 30 s and saying the run "did not hold" it.
- Discover never maps an HTTP error page (a 404, a 431 "Request Header Fields Too Large") as a screen: a press
  that lands on one is a broken way, noted "Fails: HTTP 431 at /jobs" on its input, and the run goes back to a
  screen it knows.
- Keep exploring merges an input made twice for one control on a screen's first visit, also when an older run
  pressed both: the one whose ways the other's cover goes. A way or way back through the copy moves to the input
  kept, so the merge is written, and a run restarted on its memory looks again at each screen it reaches.
- 🗺 Screens' 🖼 Pictures is 🧩 Elements: all the bot finds things by. Chips show its pictures (the picture manager as
  it was), its tree elements (the `Elements` class, each with its shot, what finds it and the screens whose inputs
  press it, filtered by a search), or both. A website bot, whose screens are told by their tree, no longer sees an
  empty tab.
- Discover on a website takes a control nested in another of its name as one input: a menu's button holding its link
  (nunu.ai's nav) was two elements, two boxes on the card and two presses for one page. The link is kept, else the
  inner one.
- A press that closes a dialog and leaves the page under it is a way back to that page's screen (`Effect.Closes`),
  no longer a change noted on the input: a dialog's Close now leads somewhere on the map.
- An input made of an element (`Button.of(Elements.CLOSE)`) shows the element's shot, `elements/close.png`, on the
  map's cards and side panel instead of an empty thumb.
- Keep exploring merges the inputs an older read made twice for one control (`home` and `home2`, a menu's button and
  its link): on its first visit of a known website screen it drops the one the read now folds, or the other when only
  the folded one leads somewhere (`TreeAnswer.SameInput`).
- A website's screen, which has no marker picture, shows its shot as its thumb on its card and in the side panel's
  head instead of a `?`.
- Keep exploring on a website walks back to a screen whose only work left is an input it presses itself (a button
  that opens a dialog). It counted only ways not yet tried, so with none left it idled until it stopped as stuck.
- Keep exploring on a website loads the page again after a press that left a list or menu open on it (a select's
  options), so the inputs pressed after it are pressed on the page as it was instead of each one "doing nothing".
- `explore wait` no longer says again the screens the wait before it found while it blocked.
- `explore wait` after `reload_sdk` waits for the replay of the held fault instead of answering the fault again at
  once. The fault stays open while it replays, so a wait answered with the stale stop until the replay said something.
- 🗺 Screens' cards box a web page's elements on the screen's shot: each element's own shot (`elements/<name>.png`)
  is matched there as a picture is, and listed under the shot when it is not on it. They were skipped without a word,
  being neither a picture nor a cut. A run still finds them by the tree.
- Discover no longer stops on a link to a screen no way may lead into, such as a site's Home link on a page two
  screens down: the input is noted as leading there and kept tried, instead of being left unwritten.
- A Discover fault raised because a settled stop was not all written replays by settling its place again, so the
  rebuilt SDK writes it; it was judged a fix that did not take.
- 🔭 Explore shows a run restarted on the rebuilt SDK as going, with its page and Stop: it compared the new
  process's start with when the run first began.

## [1.11.0] — 2026-11-16

- **What the runs did is kept on this PC, per instance and game** (2026-11-15): `DoneRecords` moved from the bot's
  state folder's `done.json` into the SDK's values of this PC (`Runs.java`, `DONE`), one row per instance, game and
  action, so several runs on several instances keep their own and a run on another bot of the same game reads them.
  The Plan tab's Goals view reads the rows of the instance and game it follows. An old `done.json` is not read: the
  first run starts with nothing done.

- **The Emulators window holds the instance it works on** (2026-11-15, `plugin.emulator.window.InstanceHolds`):
  Apply (its Google sign-in included), clone, rename and delete hold the instance from bots' runs while they work, so
  several runs started meanwhile are dealt other instances; on an instance a live run plays on, the operation ends at
  once, naming the run.
- **A run launches the game on the instance it was dealt** (2026-11-15, `InstalledGame.launchedOn`): an emulator
  app's launch target (`emu-app:pkg@LDPlayer-1`) is launched and restarted on the instance `instance()` moved the
  capture onto, not the author's.

- **Each of several runs gets its own emulator instance** (2026-11-15, `api.capture.Instance`,
  `plugin.emulator.SdkPools`): a new parameter `Instance instance()`, shown while the capture source is an emulator,
  picked from this PC's instances; an emulator capture reads its instance from it, a region kept. The SDK's pool deals
  each run one of this PC's instances into it, and when too few are free offers *Create N instances* (as many as this
  PC's memory holds), which opens the Emulators window.
- **The sample bot has a `@Pools` group** (2026-11-15, `samplebot.params.bot.FarmPools`): its account parameter is
  dealt one per run when several run at once; `SampleBotCompileTest` keeps it compiling.
- **The Emulators window's password prompt says a remembered password is kept at once** (2026-11-15): in this PC's
  credential store from the moment it is typed, until Google says it is wrong (shared's `Passwords`); so does the
  live screen's *Fill password…*.
- **A plan run chooses again what it left be once the game moves while it waits** (2026-11-15,
  `internal.plan.PlanRun`): an action held off for 5 min after three presses that met nothing is free again as soon
  as an idle round finds the game on another screen (the user answered on the screen, the game moved itself), and
  the run says so. A walk or press of the run's own frees nothing. Found live: a Google sign-in idled out its hold on
  a list the user had already answered, and the host's 5-minute limit ended it.
- **A page no screen matched is saved, masked, in the run's folder** (2026-11-15, `internal.screens.UnknownPages`,
  `PageUnknown`): once a plan run on an instance has been lost for 10 s (`Navigate.where()` empty, a gap of more
  than 10 s between looks starting the count again; a map walk's own lookups are not counted), or at once before
  `SignIn.needsYou(LOOK)`, its tree is saved as `page-unknown-NN.json` beside the run's log (ten a run at most),
  with the status and navigation bars dropped, fields empty and every text holding an `@` or a digit cut to its
  length, and an info line of the log names the file. Once per stretch lost. 🗺 Screens' rail gains ❔ *Unknown*
  (`plugin.map.UnknownPagesView`): the pages the bot's last ten runs saved, newest run first, the one picked as an
  outline of its tree (class, id, text, label, field, place). All of it is the SDK's: the run log's format and Studio
  know nothing of it.
- **The Google sign-in can run as a bot** (2026-11-15, `plugin.emulator.signin.BotSignInDriver`): a `SignInDriver`
  that opens Android's add-account page, starts the sign-in bot through `sideRuns()` on the one instance
  (`-Dbotmaker.capture.emulator`, which wins over a bot's capture source), and reads its end off its `SignInHost`:
  signed in as the device says, else what the run said Google refused (`SignIn.refused(Refusal)`, new), timed out
  after 5 minutes of its own or 15 of the user's, or cancelled, the run stopped and Home pressed.
- **Apply signs in through the sign-in bot** (2026-11-15, `plugin.emulator.signin.SignInBots`): the Emulators
  window's Apply runs `BotSignInDriver` for each account, in place of the old screen-by-screen sign-in. The bot is the
  host's catalog copy of `BotMakerDev/botmaker-google-sign-in` (`SideRuns.catalogCopy`), or, on a developer's
  computer, the checkout `BOTMAKER_DEV_SIGNIN_BOT` names. With neither, the account's sign-in fails and says why.

- **An element by the words it contains, or by the field it is** (2026-11-15, `api.screens.Element`):
  `Element.byContaining(words)` (and `.containing(words)`) finds the node whose text or label holds the words, case,
  spaces and apostrophes aside (`Couldn’t` is `couldn't`), or the tappable row just around them; `textField()` and
  `passwordField()` (and `.field()`, `.password()`) find a field by what Android states of it. For a page whose
  sentences change around the words that tell it, and whose ids reach the tree on some devices only.
- **`ScreenCheck.which(Screens.class, treeXml)`**, for a bot's own tests: which of its screens a captured tree shows,
  by the elements that tell each, as a run tells them.

- **The sign-in's host** (2026-11-15, `plugin.emulator.signin.SignInHost`): the side a sign-in run's `SignIn` calls
  reach, bound to one instance, one account and one operation, on a loopback port with a fresh token. It types the
  address, the password the batch holds, or a code (made from the account's authenticator key, three windows at most,
  else asked in BotMaker's prompt, three tries) where the run's field is, a code typed over a refused one; it answers
  `signedIn` from Android's accounts and passes `needsYou` to the operation. No answer carries a value. It closes when
  the operation is cancelled. Nothing opens it yet.
- **Apply names who drives its sign-ins** (2026-11-15): the Emulators window's Apply hands `InstanceChanges` shared's
  `SignInDriver.SCREENS`, the sign-in as it was, where the sign-in bot's driver will go.
- **`SignIn`, a sign-in run's door to its host** (2026-11-15, `api.signin`): a bot the host starts as a Google
  sign-in reads its `SignIn.request()` (an opaque id and the account's second-step method) and asks the host to type
  into a field it names (`typeEmail`, `typePassword`, `typeCode`), to say whether the account is on the device
  (`signedIn`) or to ask the user (`needsYou`). The host types each value itself; the run hears only typed or refused
  with why, and a field more than one node matches is refused, never typed into. Any other run has no request, and
  every call refuses. Blocks under *Sign-in* in the palette.
- **The Instances tab, readable** (2026-11-15): each row of the Emulators window's Instances tab names itself for
  a screen reader and Studio's `ui` tool: the instance, its emulator, whether it runs, its accounts and its
  configuration's state; an emulator's row says how many instances it has and how many run. A live test,
  `EndToEndLiveTest`, makes two instances of each emulator shown and signs each into one account, paced, when
  `BOTMAKER_LIVE_GOOGLE` lists the accounts.
- **Paced Google sign-ins** (2026-11-15): Apply's sign-ins are now one at a time from this PC, 5 to 10 minutes apart
  and at most 8 a day. Each instance is readied first (its identity checked, its clock, time zone and region set,
  three minutes after boot), and the operation says what it waits for. Delete, Make, Clone and Rename carry an
  instance's kept sign-in identity with it.
- **Make two of each** (2026-11-15): the Instances tab's button makes, for each emulator shown, the instances it lacks
  up to two, one operation each. Each is new, with its own device IDs, the light profile wanted in its configuration
  and written, and its BotMaker ID, and is left stopped. BlueStacks and MSI open their own manager instead.
- **The light profile and the RAM budget** (2026-11-15): a configuration view's *Light profile* button, on an emulator
  or an instance, sets 2048 MB of memory, 2 CPU cores and 30 fps, keeping the screen. Apply writes them and undo takes
  them back; the button reads *Light profile ✓* once the layer, or its emulator's, wants it all. Every start (Apply,
  Start, the account changes) now waits for this PC's memory and says so in the operation's step ("Waiting for
  memory: …"); Cancel stops the wait.
- **The authenticator key in the Accounts window** (2026-11-14): a Google account's *Verification* offers
  *Authenticator (BotMaker holds the key)*; picking it asks the setup key in a masked dialog (*Paste*, *Keep*), and the
  panel shows *Key held* or *Key missing* with *Set key…*/*Replace key…* and *Forget key*, never the key. An Apply's
  sign-in types the code the key gives, an alias's found under its account's main address. The header's *Default
  verification* leaves the method out; an export carries the method and never the key. A key left after switching
  away shows *Key held, unused* with *Forget key*; removing an account forgets its key first, and a merge moves the
  absorbed account's key to the one kept.
- **The Emulators and Accounts windows list LDPlayer alone, for now** (2026-11-14, the user's call): the other
  products are still discovered, started and configured where a bot names one; only the windows leave them out
  (`EmulatorsModel.SHOWN`).
- **An instance's ADB port is its own** (2026-11-14): the *ADB port* setting shows on an instance only, a copy between
  instances or a clone keeps the target's, and Compare leaves it out. An instance's row menu gets *Mark as itself*,
  which gives a running instance a new BotMaker ID: for a clone that carries its original's ID file and is shown as
  answering for it.
- **Each instance's BotMaker ID is kept in `Instances.java`** (2026-11-14): an `instance.id` row of its settings
  (`HostIds`), given the first time BotMaker connects to it, moved on a rename and dropped on a forget; ↶ stops at it.
  A bot's emulator and the core's `device` tool connect through shared's check, so another instance answering on the
  address is refused rather than driven.
- **⌖ and ✂ are on the SDK's toolbar tab** (2026-11-13): Studio shows its overlay only in dev mode now, so the two
  overlay buttons moved to the bar, after 🎮 Pilot. *⌖ Point bot at…* opens the source picker, the same choice as
  Parameters ▸ captureSource; *✂ Cut picture* cuts a picture out of what the bot reads.
- **A new look for the Emulators and Accounts windows** (2026-11-14), in Studio's light and dark themes alike:
  - One header bar: the tabs as a segmented control, Find, when it was last read, ↶ ↷ ⟳. Each emulator has a
    two-letter badge, each account an avatar, each state a pill with a dot and a word.
  - **Instances** are grouped by emulator, and Find searches name, account, game and tag. An inspector beside the
    list holds Start, Stop and Apply for one instance, several or a group.
  - **Accounts** (the grid) draws each cell as a glyph with a legend, its headers with badges and state dots;
    *Apply N changes…* says what it does, and an account's inspector shows its password, note and instances.
  - **The Accounts window** is a list and a detail panel: filter by kind with counts, edit a note in place,
    Remember… or Forget a password, open an instance from its chip.
  - **Running** cards and the operations strip show state pills (a stopped instance a bot expects says
    *Expected*), and a running operation a thin bar, filled while its step says how far it is. **Configurations** draws an instance's overridden values in the accent, no longer in bold.
- **Emulators ▸ Accounts has no + Account** (2026-11-14): accounts are added in the Accounts window, which
  *Manage accounts…* opens.
- **Shortcuts in the Emulators and Accounts windows** (2026-11-14):
  - *One account per instance* on the Accounts tab gives each instance shown its own account. An instance that
    has one keeps it.
  - Right-click an account's name to tick or untick it on every instance shown.
  - Right-click an instance's header to tick or untick every account on it, or to *Apply* only that instance.
  - *Undo ticks* takes these back with the hand ticks, as it does for those.
  - Configurations ▸ *Export…* / *Import…* moves this PC's configuration to another PC as a file: settings,
    games, tags and listed accounts, never a password. An import replaces the layers of the emulators and of the
    instances of this PC the file names, matched by name; the others stay, and ↶ Undo takes it back.
  - The Accounts window's *Paste list…* adds many accounts from a list of emails, as one change.
  - Keys: F5 reads again, Ctrl+Z / Ctrl+Y undo and redo this PC's last change (a text field keeps its own),
    and Ctrl+F goes to the filter.
- **Google's second step during an Apply** (2026-11-14): each Google account has a *Verification* in the Accounts
  window (phone prompt, code, backup code, ask, or *Default*, set in the header). A sign-in follows it: a phone
  prompt is waited for, and a code is asked in a dialog over the operations strip, one masked field cleared once
  typed and never stored (*Type the code…* on the *Needs you* row reopens it).
- **Google's account chooser** (2026-11-14): when the host starts a game (▶ Launch, a Fix, `launch_game`), the
  instance's default Google account is picked in the game's account picker, by any of its addresses. It never
  adds an account, and a bot's run leaves the picker to the user.
- **Aliases** (2026-11-14): a Google account can answer to several addresses.
  - The Accounts window lists them as chips with *+ Alias*; the list shows "+N" and Find matches them.
  - An entry another account has as an alias offers *Merge into…*, which asks which password to keep only when
    the two remembered ones differ.
  - A finished sign-in whose address Android lists differently offers *Record as an alias of…* on the strip.
  - The Accounts grid counts an account under any of its addresses, and warns when two instances hold it through
    different ones.

### Changed

- Built against botmaker-shared 0.9.0 (was 0.8.1).
- Built against botmaker-session 0.8.0 (was 0.7.1).
- Built against botmaker-studio-api 0.18.0 (was 0.17.1).
- Built against botmaker-plugin-toolkit 0.16.0 (was 0.15.1).
- Built against botmaker-plugin-host 0.13.0 (was 0.12.1).
- Built against botmaker-plugin-basics 0.10.0 (was 0.9.1).
- Built against botmaker-java 0.3.0 (was 0.2.1).

## [1.10.1] — 2026-11-13

- **The account book is in the SDK's project of this PC** (2026-11-13, host-projects phase 6): `Accounts.java`'s
  `BOOK` value lists every account this PC knows (kind, name, note; never a password, which only the OS store holds),
  and `plugin.emulator.host.HostBook` reads and changes it, each change one step of ↶. An instance's account names a
  book entry and shows the book's note; its row no longer copies it. On first use the `accounts.json` an earlier
  build kept in the window's `state/` folder is moved in as one commit, *Account book moved in*, notes and unknown
  kinds kept, then deleted. shared's `AccountBook`, which held it, is gone.
- **↶ Undo and ↷ Redo in the Emulators and Accounts windows** (2026-11-13), over `hostHistory()`: one step per
  change either window made (a settings change, a tick, a renamed or forgotten instance), its name in the tooltip.
  The bot's undo never takes these back. *Undo ticks* stays.
- **Emulators ▸ Accounts** (2026-11-13): a grid of the book's Google accounts against the instances, filtered by
  emulator or tag. A tick writes the instance's own configuration at once (unticking one its emulator lists marks it
  *removed here*, never touching the emulator's), each cell says *signed in*, *to sign in*, *to sign out*, *not read*
  or *removed here*, the last row counts each instance's accounts, and *Undo ticks*, *+ Account*, *Manage accounts…*
  and *Apply…* (the sign-ins and sign-outs of the accounts shown, never a setting or a game) sit above it. The Accounts window's *N instances* opens
  that account's row; the window's classes moved to `plugin/emulator/accounts/`.
- **👤 Accounts on the toolbar** (2026-11-13), beside Emulators and needing no bot: every account this PC knows, with
  a filter by text and by kind, its note, how many instances want it (a link to the Emulators window on those
  instances) and whether its Google password is remembered. *Forget password*, *Remember…* (kept in the credential
  store, nothing signed in), *Remove* for an account no configuration lists, *+ Account*, and *Import…* / *Export…*
  of the list, which holds the kind, the name and the note only.
- **+ Google lists the accounts this PC knows** (2026-11-13): the PC's own first, then those on no instance, then by
  name, each with its note, the instances that want it and whether its password is remembered or asked at Apply;
  *Another account* takes a new email. An account added to a configuration goes into the PC's account book.
- The Emulators window's password prompt has *Remember on this PC* (2026-11-13), ticked, hidden where the PC has no
  credential store: a remembered Google password is kept in the OS store once its sign-in is done and typed again
  without asking. Apply's confirmation says *Password remembered* or *Password asked next* on each sign-in, and
  counts the passwords it will ask.
- **The live screen has a Fill panel** (2026-11-13): tap a field on the instance, then *Fill email* or *Fill password*
  beside it. It lists the account the instance's Apply is signing in first, then the instance's own Google accounts,
  then its configuration's. *Fill password* types the password this PC remembers, straight from the credential store;
  *Fill password…* asks it in the password prompt, and an Apply signing that account in remembers it once the sign-in
  is done, when ticked. Text BotMaker can't type exactly (not plain ASCII, or `%s`) is refused. Below the screen,
  *Type other text* (a code), Back, Enter and Hide. Each fill says its length only.
- **The live screen fits your screen** (2026-11-13): the instance's picture follows the window's size and keeps its
  shape, and the window opens within the screen it is on, sized to the instance's own portrait or landscape frame once
  the first frame arrives; a size you chose, or a window you maximized, stays.
- **The assistant reads an instance's configuration** (2026-11-12): `setup`'s `configuration` names one emulator
  instance and says each wanted setting, account and game with the layer it comes from (its own or its emulator's)
  against what the instance has now, as the Emulators window shows it, with or without a bot open. It only reads:
  changing a configuration, Apply and signing in stay the user's, in the window.
- **📱 Emulators, a window for this computer's emulators and instances** (2026-11-12, spec
  `2026-11-12-emulators-window-design.md`): its toolbar button opens two tabs. *Emulators* lists every product
  BotMaker knows, installed or not, with what its instances start from and *Apply to N*. *Instances* lists every
  instance with its state, where it differs from its configuration, its accounts, games, tags and the bots seen
  launching it; columns are chosen with the table's ☰, rows sort by any column and filter by name, emulator, state,
  tag, account, game and *differs*, and a filter can be saved. Start, Stop and Apply work on the rows picked; Apply
  shows every change first, asks before removing an account, and asks each Google password once, in BotMaker's own
  dialog, kept only until that Apply ends. What BotMaker is doing shows in a strip at the bottom, each with Cancel.
- **The emulator configuration is the SDK's values of this PC** (`@SdkHostValue`, `plugin.emulator.host`: no bot names them, so they are not `api`): `Emulators.java`,
  `Instances.java` and `Accounts.java` in BotMaker's folder of this PC, never in a bot, read by no run, holding no
  password. A row a newer BotMaker wrote and this one does not understand is kept.
- **Used by**: each time a bot is opened, it is noted beside the emulator instances its `launchTargets` name.
- **An instance's or an emulator's configuration, and the Configurations tab**: *Configure…* (an instance's row menu
  or a double-click, an emulator's side pane) opens its view: each setting's wanted value, where it comes from and,
  for an instance, what it has now, with *Set here* / *Use emulator's*; its Google, Facebook and mail accounts (the
  ★ default, a note, Keep for one the instance removed); its games; *Only differences*, and *Apply N changes*. The
  Configurations tab puts every layer on one grid, filtered by text, section, emulator, tag or *overridden only*;
  a double-click edits a cell, and it compares two instances and copies one column over another.
- **The Running tab, and an instance's live screen**: every running instance as a card, all together or by
  emulator (each group with *Stop all*): a small screen taken about every two seconds while the tab is shown, how
  long Android has been up, ADB's round trip, CPU and memory, the app in front, and the open bot when it runs there
  (*Stop* ▾ stops the instance or the bot). *Show* brings the instance's window to the front; the instances a bot
  expects that are stopped are listed with *Start*. Above the cards, what the running instances hold against what
  Windows can still give, and a start that would not fit is asked about first. When an operation needs you (a 2-step
  code, a captcha), the instance's screen opens live: a click taps it there, and text typed below is typed into it.
- **Clone, Rename and Delete an instance from the Emulators window** (its row menu; LDPlayer, MuMu and MEmu by their
  consoles, BlueStacks and MSI by opening their own manager). A clone is offered "<name> copy", gets new device IDs
  and its source's configuration, and its copied Google accounts are signed out on its first start. Delete names the
  bots seen launching the instance and stops it first; its configuration goes with it. A rename takes the instance's
  configuration with it and is remembered on this PC: the open bot, and each bot opened later here, is pointed at the
  new name in its launch targets, its runner's pick and its capture source, one change Undo takes back, said in the
  plugin's log. A bot opened on another PC keeps the old name. The emulator picker's rows have *Manage…*, which opens
  the window on that instance.

- **GameLoop is no longer offered** (2026-11-12): the emulator picker, the checks row and the launch targets no
  longer list it; a launch target naming a GameLoop instance finds no instance.
- **A run with no plan watches the game** (2026-11-12): `Bot.run` with `plan()` at `Plan.NONE`, or a bot with no plan
  parameter, used to say "No plan was picked" and end. It now launches the game and keeps it up until Stop:
  it restarts the game when it crashes, hangs or dies, and keeps it in front. It presses nothing: no setup, no popup
  guard, no screen read. So a bot can be tried on an emulator before it has a plan, with the live game untouched.
- **A run keeps the game in front on every emulator**: while a bot runs, the emulator's own launcher, store, game
  center or ad in front of the game (LDPlayer's store panel, BlueStacks' game center, MuMu's ads, a stray Home) is
  put behind it again within seconds, at most every 10 s, on the launch target's instance; Google's sign-in, Play or a
  browser the game opened is left alone, and a game that no longer runs is the run's recovery's. On BlueStacks and MEmu, whose focus stays empty after a cold boot, the game in front is no longer read as
  another window, so Discovery no longer stops on it. On MEmu, a capture that turns black, as its first one after its
  window was minimised or restored, is taken once more. Where monkey cannot start an app (LDPlayer), the game is
  brought back by its launcher activity, so its running task comes forward instead of staying behind.
- A plan's step presses its action's input, where it named the action's own field: a `Do` named apart from its input
  (`waitOnTitle` pressing `idle`) said "not in the map" and pressed nothing.
- **A game that died during a run is restarted by the run's recovery, within seconds**: force-stopped or crashed with
  no dialog, with the emulator's own app in front, it owes a restart ("The game no longer runs, … is in front"),
  counted against the restart cap, and a plan waiting on its goals stops waiting for it. The bring-back no longer
  starts it itself: on Android 14 (LDPlayer) a stopped game was read as running, from a dump line that only remembers it.
- `GUARD_WORDS` is claimed by the SDK, so a run no longer says "nothing claims GUARD_WORDS".
- **The Game dialog's checks row covers the Windows emulators**: BlueStacks, LDPlayer, MuMu and MEmu show
  their setup checks, with Fix for ADB and the screen size on LDPlayer and BlueStacks, and Undo for that check's last
  Fix. An instance that is gone says whether no emulator is installed or which are. `setup`'s `emulator_checks` and
  `fix` cover them too, and `fix`'s undo puts back the check it names.
- **Sign in to Google once for every emulator**: the Game dialog's install line has a *Google account* line under
  its buttons for an Android game. *Sign in…* opens Google's sign-in in a Chrome or Edge window; BotMaker then
  downloads a game's Google Play files with that account when Aurora's anonymous accounts give none, and no
  emulator signs in. Use a secondary account. *Sign out* forgets it on this computer.
- An assistant does the same through `setup`: `google_sign_in` opens the browser window for the user to sign in and
  runs on in the background, `google_status` says which account is signed in and how the last sign-in went, and
  `google_sign_out` stops a waiting sign-in or forgets the account. No answer carries the password or the token.
  It and the Game dialog's line share one sign-in at a time: each sees and can cancel the other's.
- `list_windows` lists the desktop's windows with no bot open, where it refused for want of a bot.
- The SDK's assistant tools run when BotMaker's core serves them with no bot open; one that needs the bot says
  "needs a bot open: open_project".
- setup's `emulator_checks` and `fix` word their answers through shared's `CheckAnswers`, which BotMaker's own
  `device` tool uses too; nothing changes in what they say.

### Changed

- Built against botmaker-shared 0.8.1 (was 0.8.0).
- Built against botmaker-session 0.7.1 (was 0.7.0).
- Built against botmaker-studio-api 0.17.1 (was 0.17.0).
- Built against botmaker-plugin-toolkit 0.15.1 (was 0.15.0).
- Built against botmaker-plugin-host 0.12.1 (was 0.12.0).
- Built against botmaker-plugin-basics 0.9.1 (was 0.9.0).
- Built against botmaker-java 0.2.1 (was 0.2.0).

## [1.10.0] — 2026-11-10

- **🔭 Explore in 🗺 Screens** (2026-11-09): a view of the rail that starts and watches a run exploring the game.
  ▶ Keep exploring starts the long run (its ▾ also offers the single pass, *Explore map*) and ■ Stop ends it; neither run
  is a toolbar button any more. The view shows how long it has run, the screens known and found, the stops fixed and
  whether it waits on Claude; on the left the game as the run sees it, its readouts' areas boxed, the screen's name
  and the facts it reads; on the right what the run found, pressed, refused and stopped on, newest first, with the
  stop it waits on pinned above and the last tool Claude called.
- **🗺 Screens has a left rail** (2026-11-09): 🗺 Map, 🎯 Goals and 🖼 Pictures, one window. Goals and Manage
  Pictures are no longer toolbar buttons; they are views of the rail, each kept as it was left and re-read when
  shown again. A double click on a Goals row shows the map with that screen's tab open. ✂ Capture Templates left
  the bar too: cut a picture from the Screens panel. The toolbar shows the game button, 🗺 Screens and 🎮 Pilot.
- **Six ways to lay out 🗺 Screens** (2026-11-09): Layout ▾ picks Layered (as before), Compact (tighter gaps),
  Tree (the entrances' tree from the first screen), Hub (rings round the screen with the most ways), Organic
  (ELK's stress layout) or Groups (screens boxed in the groups their ways make, each named after its busiest
  screen; worked out by Louvain modularity, the same map giving the same groups). The pick is remembered per
  computer. The parts of a map no way joins are packed beside each other in every mode but Groups.
- **A calmer 🗺 Screens bar** (2026-11-09): the bar is Find a screen, ▶▶ Next untried, Layout ▾, − Fit +,
  ▤ Panel, ⋯ and the count, and no button is cut at the window's least width. ⋯ holds ⇄ All links, Other ways,
  Tidy, ⛶ Full screen, ↶ Undo and ↷ Redo (each saying what it takes back) and *Missed frames ▸*, moved from the
  live board. The text outline, the ⤓ PNG export and the panel's Shades section are gone.
- **Waydroid runs over ADB with no window** (2026-11-09): with "Run the game in" a private display, an emulator
  app now starts as on the desktop (`SessionBootstrap.launchIsolated` declines it), Waydroid's session under a
  headless gamescope; watch it in the Pilot or Screens. A run, ▶ Launch now and a Fix's start first set
  Waydroid's size to the bot's screen (`LaunchPreparation.prepare`), which cycles the container once when it
  differs. The background-mode box no longer offers Waydroid a private display.
- **The bot's settings are parameters, one each** (2026-11-09): confidence, the click delays, random clicks,
  the compare margin, max rounds, patience, when a run is stuck, restarts, where the game runs and the
  display and input backends are methods of the SDK's `Settings` group in `params/`, edited in the Parameters
  window. `Sdk.settings()` is no longer read: a bot that changed a setting there sets it again in the
  Parameters window (the value resets to its default, as nothing converts a managed value).
  `BotSettings.current()` and `BotSettings.use(…)` are unchanged.
- **`vm()` is a `GameVm`** (2026-11-09): `Sdk.vm()` returns `GameVm.of("win11")`, not a `String`, and its slot
  editor picks the game VM, sets one up, opens its screen and shuts it down. An old `String` body reads as
  no VM: pick it again.
- **⚙ Bot Settings, 📋 Project Setup and 🎯 Capture Source left the toolbar** (2026-11-09): the settings and
  the capture source are parameters, the VM is `vm()`'s editor, and the game button picks what to launch.

- **The game zone is a `ZoneId`** (2026-11-09): `gameZone()` in the `Game` parameters returns
  `ZoneId.of("Asia/Tokyo")`, not a zone id `String`, and starts as the zone of the computer that binds it. The
  `String` form is another type: an upgrade removes it and bind writes the `ZoneId` one, so a zone typed before must
  be set again; nothing carries it over. A parameter whose body throws, such as a mistyped zone, is said on the
  error stream and read as none.
- **🎯 Goals with no goal yet** (2026-11-09): `+ Plan` is disabled while the bot has no goal that reads, and its
  tooltip says what comes first: `+ Goal`, or, with no fact either, a `@Facts` method. The empty window says the same
  order instead of refusing "a plan needs a name and a goal for its first tier" on the press. `+ Plan` offers only the
  goals that read, and a `Plans` constant that does not read is named rather than taken for "no plan yet"
  (`PlanEdits.planWaits`, `noPlanYet`).
- **Keep exploring** (2026-11-09): a second SDK run beside *Explore map* (`SdkRuns.KEEP_EXPLORING`,
  `api/bot/KeepExploring`) plays and explores the game for hours on its own. Each round it presses an input not tried
  yet, else plays a round of the bot's plan, else walks to the nearest screen with one left. It stops on what the bot
  does not know: a screen the map lacks, a way that arrived elsewhere, one that worked before and does nothing now with
  nothing saying when, a value on screen no readout covers, inputs with no verdict (one stop listing them all), a guard
  refusal, a crash, nothing pressed for 15 minutes. A stop waits for a command; nobody answering in 10 minutes parks it
  and the run goes on avoiding its place. A foreign window or system dialog never parks: the run waits until the game
  is in front again. A resume reloads the bot as its next generation and checks the fix took where the stop was; the
  same stop again says "the fix did not take". The journal is `explore/` in the SDK's state folder of the bot:
  `events.jsonl` (appended, read back past a cut last line), `queue.json` (the parked stops) and `command`
  (`resume <id> [ignore]` or `stop`). The run property `botmaker.explore.hours` gives it a budget.
- **The `explore` tool** (2026-11-09): the assistant's half of *Keep exploring*. `wait` blocks (a watch on the journal)
  until the run stops, finds a screen or ends, and answers the open stop whole (frame path, text read, facts, last
  presses), else a stop parked since the last wait, else the new screens, else "still running" with the counts.
  `status`, `queue`, `resume` (answers once the run reloaded, or with the compile's errors; one resume at a time, a
  second of the same stop answers the first's generation) and `stop`. A parked stop can be resumed while the run plays.
  The journal now says when a run began and ended (also when it threw), and each call of the tool.
- **The bot reloaded in a running run** (2026-11-09): `internal/explore/Generation` compiles the bot's sources in the
  run's JVM into `target/botmaker-explore/gen-<n>` and loads them child-first over the run's own loader, so a fix that
  adds a readout or an input takes without restarting the game. A compile error refuses the reload with its errors and
  the classes in use keep serving. Installing a generation re-reads the managed values, the game's settings (the capture
  source stays), the map and the facts; values set during the run move to the reloaded classes
  (`RunParams.newGeneration`). `InstalledGame.settings` is `install` without the capture source.
- **Guards before a press** (2026-11-09): what a run exploring on its own checks before each press, general to any
  app. It presses nothing while another app or a system dialog (permissions, the store, an account sheet) is in front
  of the game, nothing on a password or payment field, nothing without a verdict or marked never, and nothing free
  beside a currency sign or one of the author's words: `@SdkValue(SdkValue.Id.GUARD_WORDS) public static List<String>
  guardWords()` in `Sdk.java`, empty until the author lists the app's own (`Buy`, `Acheter`). An input that spends
  passes the text check.
- **Every input has a verdict** (2026-11-09): whether a run exploring on its own may press it. `.free()` spends nothing,
  `.spends(Progress::gems)` spends what a fact counts, `.never("real money")` is never pressed, and an input with none
  is not pressed until it is judged. `never(why)` is one of the verdicts now. The assistant gives verdicts with
  `crop_pictures`' `verdict` or `edit_map set_verdict` (several in one call), and `read_map` shows each input's and
  lists the inputs that have none; by hand, the cut form's *exploring alone* and the picked input's *Exploring alone*.
- **A `@Facts` group is locked on the canvas** (2026-11-09): only a run writes facts, so Studio shows the group
  read-only; its values are seen in the Parameters window. `@Facts` carries the contract's `@Param.WrittenByRun`.
- **Areas beside a picture replace zones** (2026-11-09, breaking): a readout, a caption's words and a drag's drop are an
  `Area` — `Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1)`, the box 1.2 of the icon's widths right of its top-left corner, 3
  icons wide and 1 high. A run finds the icon and reads there, so the box follows it wherever and at whatever size the
  game draws it; a negative offset is left of or above it, and an icon not shown reads nothing. `Zone`, `Anchor`,
  `Zones.java`, `CaptureSource.region(Zone)` and the `save_region` tool are gone, with no deprecated release. The
  assistant's `edit_map add_text`, `add_readout` and `set_input`'s `dragInto` take an `anchor` picture and a `box` of the
  last screenshot and measure the area themselves; the cut form's readout, words and digits pick the picture beside them.
  A bot that named a `Zones` constant no longer compiles: recut each area beside its icon. On a block an area is a
  read-only pill, the anchor's thumbnail and `1.2, 0 from gold_icon, 3 x 1`, warning when the picture's file is gone.
  `which_screen` says why a readout reads nothing: `coins nothing (coin_icon is not shown)`, or its box placed off the
  screen. By hand, the cut form's *A picture to measure an area from* cuts the icon in the same go as its readout,
  saved as a picture of no screen, and the readout's *beside* lists that cut first. The live board draws each readout's
  area, named, where its icon shows now, so it follows the icon as the game moves or rescales it.
- A Digits set reads the marks a game writes a number with (2026-11-09): `save_digits` saves `.`, `,`, `/` and the
  `K`, `M`, `B` multipliers beside the digits, so `37.1K` reads 37100 and `300/300` reads 300, and it splits glyphs
  that touch to the count of characters shown. `Navigate.number` and a number fact read from a text readout parse the
  same way: `350/500` is 350, no longer 350500.
- `read_map` names a popup with no way out mapped, where a walk that meets it stops (2026-11-09).
- `which_screen` says what each readout of the screen shown reads (2026-11-09).
- A toast's words propose a `Blocks` state only for buttons on the pressed one's screen, never an alike shade on
  another screen (2026-11-09).
- `edit_map add_readout(screen, name, zone[, digits])` makes a screen read a Zones area as a readout, by OCR or by a
  Digits set (2026-11-09). Until now only a cut on the overlay board made one, so an assistant could not give
  `add_fact` the readout it asks for; its refusal now names `add_readout`.
- **Flows are gone: a bot runs a plan** (2026-11-09, the user's call: deleted outright, without the two-release rule
  and without `@Migrate` rules).
  - Removed: `api.flow` (`Flow`, `FlowLayout`, cards and arrows), `api.bot.Outcome`, `ActivitySwitch`,
    `api.plan.Routine`, the `FLOWS`, `FLOW`, `FLOW_LAYOUT`, `ROUTINE`, `SKIP` and `ACTIVITIES` ids, and the
    🔀 Activity Flow window. A bot that used them no longer compiles; Studio's upgrade repairs what it can.
  - `Bot.run(Sdk.class)` replaces `Bot.runFlow`. It runs the plan the `plan` parameter picks
    (`@SdkValue(SdkValue.Id.PLAN) public Plan plan()` in `params/…/Running`, one of the bot's `Plans`); with no plan
    it says so and returns. `Run` (home, setup, notes) stays, in `api.bot`.
  - A chore is a `Do` of its screen, or a `Custom` input for work a press cannot say; what was an activity's body is
    a plain method of the bot.
  - `BotSettings.maxRetryAttempts` is gone, and so is the watchdog's per-activity counter: a stuck run recovers
    through the home and the plan picks again.
  - Live's *⏺ Record into…*, the screen cards' ⚙ activity pills, the overlay's activity targets and pictures' activity
    tags are gone with activities. 🖼 Manage Pictures, its tag picker and the assistant's list_tags show custom tags
    only; every tag can be renamed and deleted. A stuck step no longer walks back to the screen its last
    `Navigate.to` reached: the run goes home.
  - The assistant's `edit_flow` is gone; setup's `set_run_method` sets the run's home or setup. The guide's Build and
    Trial stages speak of actions and the plan.
- **Light effects and action cost** (2026-11-09).
  - `Do.takes(Duration)` says how long an action keeps the game busy once pressed. The planner counts it beside the
    walk: of two actions serving a goal the quicker in all comes first, and a tier's quick goals before its slow ones.
  - After a press that holds, a goal the action serves counts as met until one of its facts is read again; a goal no
    fact tells (a bot's own method) until the action comes due again. The next round moves on instead of pressing
    the same action twice before its effect is seen. A plan never ends on an assumption: it plans again from what
    the game says.
- **Dailies by reset** (2026-11-09).
  - `Reset.daily(LocalTime.of(5, 0))` is when the game starts a new day, `.in(ZoneId.of("Europe/Paris"))` when it has
    a zone of its own. `Do.daily` takes a `Reset` (it took a `LocalTime`), and `Goal.done(…).since(reset)` is met
    when the action held since the game's last reset: a press at 04:59 and one at 05:01 count for two days.
    `.within(Duration)` stays for real durations; a goal takes one or the other.
  - A reset with no zone is read in the game server's zone, the new game parameter `gameZone` (a zone id, blank for
    this computer's). A run and the 🎯 Goals view both read it; a zone that does not exist falls back to this
    computer's and says so. A clock change keeps the reset at its time of day.
  - The 🎯 Goals view says a daily goal as "done since 05:00 (Europe/Paris)".
- **Waits and deadlines** (2026-11-09).
  - A walk waits on what the game shows, never a fixed sleep: after an on-sight press, a press with nowhere to lead
    and between the copies `Pick.each` presses, it waits for the game to answer and hold still (two looks alike), up
    to two seconds; a press that changes nothing goes on after 600 ms, as before. A screen with no marker is taken as
    reached once the game holds still, not after one blind look.
  - Every wait of a walk stops at once on a game the run finds frozen, the popup and result waits too.
  - A walk has one deadline: twice the time its way takes by the map, plus a step for each replan. Past it,
    `Navigate.to` ends stuck and says the ways took longer than the map says. ExploreMap's 30 s for one way now bounds
    the way while it runs.
  - The bot settings' restart cap has its label and range in the settings editor.
- **Facts under a panel, composed conditions** (2026-11-09).
  - While a panel (`Setup.panelOf`) covers its screen, `Navigate.isOn(screen)` is false and the run is on the panel;
    the screen's readouts are not read until the panel is gone, so no fact is read off a covered screen.
  - An input's `.when(…)` that is a `Need` (`Need.above(Progress::level, 4)`) or a composed condition
    (`Condition.all(…)`, `any`, `xor`, `not`, `Condition.of(Bot::m)`) is kept when Studio writes the screen back;
    it used to vanish. A plan's goals and actions write the same conditions.

- **A run walks the map as the assistant does** (2026-11-09).
  - A way back with no input of its own clicks the bot's `close_x` picture in a run too, as Discovery's walks always
    did: such a way is no longer dropped from every path of a run, and ExploreMap takes it.
  - ExploreMap presses a tab's copied way, and a way back through another screen's button, on the screen holding the
    button, instead of reporting it missed.
  - A marking button that is `occasional` or has a `when` is no longer a required marker: its screen is told while it
    is away.
  - A read of words that fails is unknown, never "no words": a screen told or ruled out by words is not told on it,
    and the facts of that look are left as they were, so a flag never reads as false.
  - A strip marked `leaving` makes each of its buttons leaving, as its other traits already did.

- **A plan run recovers when it is stuck, and stops after too many restarts** (2026-11-09).
  - The watchdog looks once a round of a plan run: a game Android says crashed or stopped answering is restarted, a
    frozen game recovers, as in a flow.
  - A plan run that acts for `BotSettings.stuckAfter` (10 min by default) with no screen change, no goal coming to be
    met and no press proven done is stuck: the action it was on is left be for 5 min, and the run recovers (home on
    the map, else a restart). Idling toward a due time is never stuck.
  - Past `BotSettings.restartCap` restarts of the game within `restartsWithin` (5 in 30 min by default), any run
    stops and says why, instead of restarting forever. A recovery that only got home is not counted.
  - `BotSettings` gains the `recovery` part; a bot that builds `new BotSettings(…)` itself passes it (or `null` for
    the defaults).

- **A plan run proves a press before it counts it, and keeps looking while it idles** (2026-11-09).
  - A press whose check reads facts is kept as done only once those facts were read after the press. A press that
    leaves the game on no screen of the map first clears what covers it with the map's close buttons; when the check's
    facts still cannot be read there, the next round walks to a screen that feeds them and reads them before it plans.
    A press never proven keeps no record, and three in a row leave the action be for five minutes.
  - An idle no longer sleeps until the next goal is due: every 30 seconds it reads again the facts of the screen the
    game shows and does what that screen does on sight, so a goal that falls back unmet is acted on at once.
  - An action the walk came for is no longer left be for five minutes when, once there, something on the way goes
    first: that one is done, then this one.
- **A plan run waits instead of stopping, and never presses in a loop** (2026-11-09).
  - An action blocked only for now is looked at again a minute later: a need or a `when` saying no, or no way to its
    screen now. Its goal waits, and a tier below acts meanwhile. Before, `buyEnergy.needs(gems ≥ 50)` with 10 gems
    ended the run as stuck. A run ends stuck only when nothing can ever change: a `.once()` done, a retry given up,
    an `.until` met, an input the screen does not hold.
  - Presses are at least a second apart. An action pressed three times in a row, each holding, while none of its
    goals comes to be met, is left be for five minutes.
  - An option too deep stops the plan only when it is what stops the tier taken, not when it belongs to a goal the
    planner passed over. Goals that need each other are said as a loop ("needs X, which needs it") in the run and in
    🎯 Goals.

- **🎯 Goals** (2026-11-06), on the SDK's toolbar tab beside 🗺 Screens. It shows one card per goal of a plan, with
  what the goal asks and whether it is met. Each card lists the actions serving the goal, in the order a run would try
  them. A row shows ★/⤓, the action, its screen, why it is or is not a choice, and the screens and time a walk to it
  takes. Beside the cards is the route to the picked row: only the screens crossed, numbered, the action marked.
  - A double click opens the action's screen in 🗺 Screens.
  - Drag a row onto another to try it first: `.over(() -> Screens.X.y)` is written. Drag it onto ★ or ⤓ to write
    `.first()` or `.last()`. A drag that would make `.over`s loop is refused, with the planner's sentence.
  - During a run, the action the run is on is marked.
  - Above the cards, the plan's tiers are shown as rows of goal chips. A met goal is struck through. A waiting goal
    shows ⏳ and the time it comes due. Drag a chip onto another tier to move it there, or onto *＋ new tier* to give
    it a tier of its own; `Plan.of(Plan.tier(…), …)` is rewritten, and a tier left empty goes.
  - *+ Goal* adds a goal to `Goals.java` from a fact and a `Need` shortcut (`Goal.of(Need.atLeast(Progress::gold,
    100))`, named `GOLD_AT_LEAST_100`). A whole-number fact takes at least, at most, above, below or equal to; a flag
    takes is true or is false; a text takes equal to. *+ Plan* adds a plan of one tier, one goal, to `Plans.java`.
  - Warnings, in 🎯 Goals (⚠ above the tiers) and in read_map (2026-11-08): a goal no action serves, a goal no plan
    names and no action needs, actions whose `.over`s go round in a circle, sub-goals nested deeper than 4, and an
    action on an input marked never.
  - Discovery proposes `.serves` (2026-11-08). When try_input presses an input, the facts its screen's readouts show
    are read on the frames before and after. A goal whose check turned from no to yes is proposed: try_input says so,
    read_map lists it, and 🗺 Screens shows a 🎯 badge on the input. Nothing is written: the author adds `.serves`.
  - Studio now reads `Plans.java`, `Goals.java` (the new `@SdkValue(GOALS)` open set) and every `Do` field of
    `Screens.java`.
  - `Do.needs`, `until` and `checks` are no longer `@Link`s: Studio reads them by `PlanTypes`' own declaration. A goal
    written with `Need` writes back with `Need`.
- **A run can run a plan** (2026-11-06). The new `routine()` parameter, picked in the Runner, is a flow or one of the
  bot's `Plans` (`Plans.java`, beside `Goals.java`). A plan runs round after round: it walks to what matters most, reads
  an unknown fact on the way first, presses, checks, and idles until the next goal is due. Each decision is a line of
  the run's trace. `flow()` is deprecated: while `routine()` is none, a run still takes it; it goes next release, so
  pick the flow again under `routine` in the Runner.
- **`Condition.nor`, `nand`, `xor` and `xnor`** (2026-11-06), three-valued like `all` and `any`: `xor` and `xnor`
  answer unknown while any part is unknown.
- **A planner chooses what a plan does next** (2026-11-06): the tier, the goal, the action and the route to it, and
  why each other action is no choice. An `.over` cycle is refused when a plan runs.
- **Goals and plans can be written down** (2026-11-06). `Goal.of(Need.atLeast(Progress::gold, 100))`, `Goal.of(GameLogic::eventFinished)`
  or `Goal.done(() -> Screens.MARKET.claim).within(Duration.ofDays(1))` says what is wanted, and `Plan.of(Plan.tier(…),
  Plan.tier(…))` what matters most. `Need` also has `atMost`, `above`, `below`, `is`, `not` and `equalTo`; a fact unknown
  or stale answers unknown.
- **A screen says what is done on it** (2026-11-06). `Do.press(chest)` is a field of its screen beside the input it
  presses, and says what it serves, needs and how often: `.serves`, `.needs`, `.first`, `.last`, `.over`, `.every`,
  `.daily`, `.once`, `.until`, `.checks`, `.onFail`. One marked `.onSight()` is done whenever a run's walk comes to its
  screen, it shows and it is ready: an ad closed, a free reward taken. `Navigate.press(Screens.MARKET.claim)` presses one
  from a flow. Either way the bot's `.botmaker` folder keeps when it was last done and whether its check held. A plan
  run chooses among the rest, and 🎯 Goals shows them.
- **A screen can hold your own Java as an input** (2026-11-06). `Custom.of(Puzzles::solve)` is a field of its screen
  like a button, for what is no press: a puzzle solved, a swipe computed. `Navigate.press(Screens.PUZZLE.solve)`, or a
  walk through it, runs the method once. Discovery and ExploreMap never run it, and the map shows it with a `</>` sign
  and its method reference.
- **Facts are `@Facts`, and a screen's readout says where each is read** (2026-11-06). A group of facts is marked
  `@Facts` (a bot need not be a game); `@GameState` is deprecated: Studio's upgrade renames it below `src`, but the copy in `starting-params/` is the
  author's to rename by hand, since the fitter restores it. A readout feeds a
  fact itself: `Readout.digits(Zones.GOLD, Digits.GOLD).into(Progress::gold).staleAfter(Duration.ofMinutes(30))`,
  read whenever its screen shows while the fact is unknown or stale, an hour unless it says. `@ReadOn`, `@StaleAfter`
  and `@Assumed` are deprecated: they still work, but a readout naming the fact wins over `@ReadOn`, and the
  assistant's `add_fact` writes the readout's `.into(…)`, and, given a fact already there, only that. Move each
  `@ReadOn` onto its screen's readout, by `add_fact` or by hand, before the next release deletes them. A flag
  `add_fact` adds is unknown until a step sets it, no longer assumed false. The runner's fact reader is `RunFacts`.

- **The SDK's parameters carry no category** (2026-11-05): the Parameters window lists them under their groups,
  `Running` and `Game`. The sample bot's `params/` follows.

- **The SDK's parameters sit in two groups, and `skip` is gone** (2026-11-05). `flow` and `doSetup` are methods of
  `params/com_github_botmakerdev/botmaker_sdk/Running.java`, `launchTarget` and `captureSource` of `Game.java`
  beside it; each group is a heading of the Parameters window. On its next open Studio moves each method from the
  old `Sdk.java` group with its value, in `params/` and `starting-params/`, and deletes the emptied pair. The `skip`
  parameter is gone: no run reads it, `SdkValue.Id.SKIP` is deprecated for removal with `@Migrate.Dropped`, and
  `.switchable()` on a flow card no longer lets the person running the bot switch it off.

- **The SDK's open step asks and starts only where there is a screen** (2026-11-05). The core hosts the plugin too,
  so the offer to move pictures and, on Windows, the VM keeper run only when `hasUi()` is true.
- **`Params.set` writes at the running bot's Java** (2026-11-05): a during-a-run value is written at the bot JVM's
  `Runtime.version().feature()` (`JavaLevel.running()`), so a long String in a pre-15 bot is a plain literal.
- **The value grammar comes from `botmaker-java`** (2026-11-04): it left `botmaker-plugin-host`, and JDT arrives with it
  rather than by its own line in this pom. Nothing changes for a bot.
- **The SDK's editor writes no Java text** (2026-11-04). A screen's `when` that tests a fact,
  `Params.when(Progress::gold).atLeast(5)`, is a typed value (`ParamCheck`) written and read through declared
  calls, `Params::when` and `When::atLeast`/`atMost`/`is`/`isTrue`; an activity not written yet is
  `ActivityBody.none()`, a declared call of its own. `PluginLayersTest` fails a `plugin/` class that splices
  Java (Rule 5).
- **edit_map's way_when, input_when and look_when take a fact by fields** (2026-11-04): `fact`
  (`Progress::gold`), `test` (`at_least`, `at_most`, `is`, `is_true`) and `value`, checked against the fact's
  type, in place of Java in `method`. `method` takes a method reference only, as do crop_pictures' `when` and
  the Screens window's menus. A test against a constant of the bot's own type is refused: write it in the bot's
  Java.
- **The SDK's holders are `SdkValue.Holder` constants** (2026-11-04), following the contract: every `.in` names
  one, and `SdkValues.HOLDER` is gone. Each holder keeps the class name bots already have (`Sdk`, `Flows`,
  `Pictures`, `Screens`, …), so no bot moves; `SdkHoldersTest` pins them.
- **Claude keeps facts about the game** (2026-11-04): `edit_map` `add_fact` adds a value a run keeps to a `@GameState`
  group, read off a screen's readout (`holds` text, number, shown) or set by a step (`flag`). An input's, a way's or a
  look's `when` takes `Params.when(Progress::gold).atLeast(5)` as well as a method, checked against the fact's type.
  `setup` `game_facts` lists during-a-run values with their age, and `forget` removes one. Tool descriptions were
  shortened to stay within the budget.
- **A run's text is never written as Java** (2026-11-04): `Params.set` writes a value as data at any depth, so text read
  off a game cannot become code, even inside a list; such a value stays in memory for the run and the file is left alone.
- **`Params.set` refuses a value of another type** (2026-11-04): generics let `T` widen to `Object`, so a `String` could
  reach an `int` parameter and be written as Java source; it now throws `IllegalArgumentException` and writes nothing.
- **A run writes its own parameters** (2026-11-04): `Params.set(Progress::level, 5)` keeps a
  `@Param.Shown(changes = DURING_RUN)` parameter in `params/` and the run sees it at once through
  `Params.get(Progress::level)`; `Params.when(Progress::level).atLeast(5)` is a condition for any `.when(…)`. A value
  that cannot be written stays in memory for the run, with one warning. Every bot now carries `botmaker-plugin-host`
  and JDT, about 10 MB.
- **Run parameters live in the SDK's group in `params/`** (2026-11-04): `flow`, `doSetup`, `skip`,
  `launchTarget` and `captureSource` are methods of `params/com_github_botmakerdev/botmaker_sdk/Sdk.java`, this
  computer's, with a committed starting copy under `starting-params/`. `runFlow(Sdk.class)` finds the group from
  the holder (`…plugins.<g>.<a>.Sdk` reads `…params.<g>.<a>.Sdk`). `launchTargets()` and `vm()` are the
  author's bot data now: static `@SdkValue` methods of the holder `Sdk`, no longer `@Param` fields.
- **Game facts, parameters written during a run** (2026-11-04): a `@Param @GameState` class in `params/` declares what
  the game shows, each method a fact, its body the value and `@Param.Kept(at)` when a run wrote it: private to this
  computer, never in git, a publish or a `.bmk`. `@ReadOn(screen = Screens.Home.class, field = "level")` says where it
  is read (`int`, `boolean` as shown or not, `String`, an enum's constant); whenever a run is on that screen and the
  value is older than `@StaleAfter(minutes = …)` (1 h unless said) it is read, never by going there for it;
  `Params.refresh` goes there for a flow that needs it fresh. A fact never written, or stale, is unknown
  (`Params.known`), and its conditions (`Params.when(…).atLeast`, `atMost`, `is`, `isTrue`) say unknown, so a way it
  guards stays open; `@Assumed` answers the method's value until written; `Params.forget` sets it back. A game account
  is a plain parameter of the bot: the SDK keeps nothing per account.

- **Conditions answer yes, no or unknown** (`api.screens.Answer`, `api.screens.Condition`). Any `.when(…)` takes a
  `Condition`: `Condition.of(GameLogic::eventOn)` (true yes, false no, a throw unknown), `Condition.all`, `any` and
  `not` with three-valued logic. It holds unless it says no, so an unknown never closes a way; a plain
  `BooleanSupplier` still answers yes or no. Every `.when(BooleanSupplier)` keeps its signature. A stop inside a
  condition still ends the run. 🗺 Screens reads such a condition as it is written and keeps it; its menus still
  set only a method reference. Explore map tries a way only when its condition says yes.

- **A restart in a private display brings the game back.** When ending the game took Waydroid's session down
  (a leftover process force-stop could not end), the run closes its display and brings up a fresh one, never
  Studio's offered display again, which launches nothing; otherwise it starts the game again where it was.
- **A frozen game is caught in every run.** The watchdog now watches the game's picture: when it stays the same
  for `BotSettings.frozenAfter` (60 s) while the bot keeps clicking, swiping or typing, the run stops with "The game
  looks frozen" and recovers, between activities as for a stuck bot. Before, only a vision loop clicking the same
  picture over and over noticed; a bot waiting on pictures or walking the screen map did not. A still picture with no
  input is a game waiting, never a frozen one. Vision loops and screen walks use the same rule, and a screen walk on a
  frozen game ends at once with that reason instead of timing out step by step.
- **Explore map starts where the game is.** A game that no longer shows the map's start screen is walked from the
  screen it shows (waited for up to 60 s while it opens), and every screen the walk did not reach from there is tried
  on its own; why it found no screen at all (frozen, nothing seen, no screen of the map) is said in the report.
- **Explore map says a screen it could not get to**, even after a game restart, so a map whose start the game no
  longer shows ends with "Never reached: …" instead of in silence.
- **Explore map, a run beside your bot's.** Studio shows *▶ Explore map* for a bot on the SDK: it starts the game
  and walks the bot's whole screen map without the bot's `main`, every screen and every edge once, and says what did
  not go as the map says: an edge that arrived elsewhere, nowhere or too late (a warning), a screen whose pictures
  no longer match, and a screen never reached (errors), then one line of counts. They reach the end-of-run dialog and
  the Reports tab like any run's problems (*Failed moves* shows the edges). It is never stuck for ever: each edge gets
  30 s, the walk 30 min and 5 game restarts. An edge whose method says no, whose button is locked, greyed out or shows
  another look than the one it needs, or a way back with no button, is not taken. Stopped midway, it keeps the
  problems it found so far.
- **Recoveries that fail in a row wait longer each time**: 2 s after the second, doubling to 60 s, until a pass of
  the bot ends well. A game that could not be captured was restarted 456 times in 150 s, a new launch each time.
- **A Screens report in Studio's Reports tab.** Every line the SDK says while it knows the game's screen carries
  that screen; a `Navigate.to` that does not arrive says where it went from and to, at its level (stuck: a warning;
  missing: an error), and, when the game showed none of the map's screens, `screen=none` with the screen it was
  going to. As a run ends, one line per screen says how often the run came to it and how long it stayed. The SDK
  declares four views of them: *Problems per screen*, *Failed moves* (from × to), *Unrecognised screens* and *Time on
  screens* (your own runs only).
- **What a bot reads off the screen stays on the machine**: `Text.read`, `readDigits`, `lastMatch`,
  `lastMatchList`, `TextMatch.text` and `Navigate.read`/`number` carry `@ReadsScreen`, so a report sent to the
  bot's author shows `…` for what they returned.
- **A run reaches its host through the contract only.** The SDK writes its lines, its run's details, its overlay
  events and `Ask`'s questions on the run channel its host hands it (`onBotRun`), never through shared's log or
  telemetry. Studio's run agent hands that channel over and writes the run's `run.jsonl`; a run with no host (a
  plain `java` launch) prints its lines to the console, and `Ask` asks on the console. A wait's miss frames go in
  the channel's run folder (`RunChannel.folder()`), none when it has none.
- **A run's log says why, at the right level.** A bot's run hands its host the SDK's details: the flow, the launch target's kind, the game's version (best effort, `unknown` when it can't be read in 2 s), the platform and each plain `@Param` value; each line names
  the bot's own line that led to it. A level says who handled the result: a walk *stuck* is a warning naming the
  target, the last known screen, the steps walked and the target's markers' scores now; *missing* is an error;
  *not now* and *locked* are information, the bot's code handles them. A fallback that rescued the run warns: the
  flow's walk back, the watchdog's dialog and stuck checks, `supervise`'s recovery. A problem is said once, where
  it is thrown: the recovery that catches it says information.
- **`Debug.log` lines are kept while debugging is off**: the run's log holds the last 50 and writes them just
  before the next warning or error, so a quiet run's problem comes with what led to it.
- A run's miss frames go in the folder shared's run log names (`RunLog.newFolder`), so a run's log and its
  frames share one folder. Nothing a bot sees changes.
- **The assistant types in an emulator's app through the emulator's text input**, as a run does: in a private
  display a key synthesised over X was mapped by the host's layout (AZERTY typed "Cloudzold" for "Cloudwold").
  An emulator field's Enter is the emulator's own key.
- **try_input tells a screen left by its markers, not by how much changed**: a game whose background moves
  changed much and left nothing, a tab whose rows change changed little and left. After a try the screen is read
  on until it holds still a second: its own markers (a tab's shared bar left out) gone means it left, gone and back
  means it was redrawn in place, still there means it stayed, within 10 s at most. A marker dimmed under a popup
  still counts. A screen with no marker of its own is told by the pictures of its buttons that show; with neither,
  the try is refused until a marker is cut. The share of the screen changed now only tells a popup or a change
  over it from a change in place.
- **A walk presses no key**: Escape asked to quit the game or closed the wrong screen too often. A way back
  with no input is the game's usual close button; a popup closes by its way out, else that button; a way that
  is a key is never taken. A walk that needs one ends *missing* and says to map the button that does it, so a
  map that relied on Escape needs its back buttons cut.
- **try_input reads what a click opened more surely**: a screen named by `opens` is waited on up to 10 s for
  its marker (a web page still loading); a click that changes little but takes the screen's markers away left
  it (a tab whose title and rows change), instead of being noted as a change in place; a failed walk back says
  why.
- **A walk plans no way back after a way in from elsewhere**: a screen's way back returns where the game came
  from, so a path no longer enters a page from one screen to leave it by the way back to its parent (User
  Agreement, opened from Menu user center, went round to Menu user center).
- **A walk that goes round stops**: a walk that comes onto one screen a third time ends stuck, naming the round,
  instead of going on to its step limit (a way back that asked "Quit the game?", whose Cancel showed the screen
  again, went round 309 s).
- **No Android popup over the game**: an emulator a game is started on, or a run joins, gets Gemini, the assist
  gestures and heads-up notifications shut off for good, besides Do Not Disturb for the run.
- **🗺 Screens goes where you click**: a click on an input, its box on the Screen tab or its row in the panel, opens
  the screen it leads to; a right-click picks it with its editors, as a click did. The jump bar has `↩` back to the
  screen it opens from, beside its ways out. *Shades the game shows* is a folded part of the map's panel, no longer
  open on its first look.

- **A screen is told by its parts that mark**: `public final Mark title = Mark.of(Pictures.TITLE);` (or a `Caption`,
  or an `Element`), and any button, text button or element readout made `.marking()` — a button by any of its looks,
  so a dimmed one still tells it. `.absent()` on a part says the screen never shows it. `Setup.markers`, `absent`,
  `texts` and `elements` are deprecated: Studio moves them to parts when it saves a screen, and the assistant's
  `edit_map` `move_markers` moves every screen at once. `read_map` says two screens told by the same parts, and a
  screen whose parts all show on another, naming the part to add.

- **A bot names its own button states**: a look's state is a `ButtonState`, the SDK's NORMAL, SELECTED or DISABLED,
  or a constant of the bot's `@SdkValue(STATES)` class `States` — `enum Blocks implements ButtonState { MAXED }`
  (never pressed) and `enum Presses implements ButtonState { BADGE }` (pressed as usual). 🗺 Screens' look pickers
  and the assistant's `state` offer them and add a constant when a new one is named (`Blocks.MAXED`). A press on a
  bot's blocking look is `Pressed.Result.BLOCKED`, and `Pressed.state()` says which look stopped or carried it, so
  a flow can `switch` on it. Deprecated, with rules: `State.BADGE`, `LOCKED`, `DONE`, `BUSY` (`@Migrate.Dropped`:
  name them in `States`), `Pressed.Result.LOCKED`, `FINISHED`, `BUSY` (migrated to BLOCKED).
- **A version of a button computed by colour, learned once per bot**: `@SdkValue(SHADES) Shades shades()` in
  `Sdk.java` lists the game's `Shade`s — dim, grey, bright, tint or fade, each a gain and an offset per channel
  (`shown = gain × cut + offset`), a tolerance, a cause and the state it means. A button's usual look that matches
  where its pixels fit a shade (least squares over the picture's opaque pixels) shows that shade's state, so one
  button seen dimmed teaches a run that every dimmed one is `Disabled`, with nothing else cut. A shade the bot's own
  input causes (`HOVER`, `PRESS`, `FOCUS`) means `Normal` and applies only to the button the cursor, the last press or
  the focus is on; an emulator has no hover. A tint can drop a match below the confidence, so a run matches the cut
  tinted too, one more match per tint shade. which_screen says the version beside a match (`dimmed → Disabled`). A
  bot with no shade sees none: the built-in dim check (0.7 of the light, half the colour) is gone. Discovery learns
  shades in a later release.
- **Versions computed by geometry**: three more `Shade` kinds, each with a `Shade.Geometry` (ring, smallest and
  largest size, dx, dy, in the cut frame's pixels, scaled to the frame as places are). `GLOW`: a ring around the
  match lighter than the frame beyond it by the shade's offset. `SCALE`: the match bigger or smaller than the cut,
  or either end of a pulse; a run also matches the cut drawn at each learned size, near each match or the
  picture's place, so a map's poll stays within 1.3× of none. `SHIFT`: the match off the picture's place by the
  learned move. A colour shade writes `Shade.Geometry.NONE`.
- **Discovery deduces versions from what it sees**: which_screen fits each button it finds against its cut and says a
  version (`shop shows dimmed, as play did`). The same change on most of a frame's buttons is a shade over the screen,
  never a version. A change seen on two buttons is proposed, and `edit_map learn_shade fit <id>` writes it into
  `Sdk.shades()` (a dim, grey or fade means Disabled). A change on one button is only said. A part a button shows and
  its cut lacks (a lock, a badge) is said with its place. What was seen is kept between Studio starts. In 🗺 Screens,
  with no screen picked, *Shades the game shows* lists them: Learn with the state picked, ✕ to forget a learned one.
- **Discovery learns what a version means**: try_input pressing a button that shows a version keeps what came of it.
  Nothing changed means Disabled; a toast's words propose a state of the bot's (`Blocks.NOT_ENOUGH_GOLD`) for the
  author to confirm; an answer (a screen opened) means it does not block, a `Presses` state. A version gone when its
  button is seen again is Disabled; one still shown in a later Studio session proposes a lasting `Blocks` state. A part
  a pressed button showed that blocked is cut as its Disabled look, `<picture>_disabled`. `edit_map learn_shade` takes
  `state` (`Blocks.MAXED`, added to the bot's States), needed when the proposal asks for one; the map panel presets it.
- **Discovery learns how buttons answer the bot**: `edit_map learn_interactions` (🗺 Screens: a screen's *How buttons
  answer the bot* ▸ Try on this screen) hovers two of the screen's buttons on the game, holds each mid-press and
  releases off it, and Tabs twice. A change two buttons show alike is proposed as a Hover, Press or Focus shade meaning
  Normal, kept by `learn_shade fit hover-…` (the panel's Keep), one per cause; nothing is written by trying. An
  emulator tries the press only. It stops when the game leaves the screen, waiting after each press for the game to
  answer, so a press the game took never lets the next one land on the screen it opened.

- **Fixed, met mapping Sword x Staff**: `try_input` with a spot's field (`slotWeapon`) pressed the spot's anchor
  button instead of the spot; it presses the spot beside its anchor now. A field named in camelCase
  (`add_spot field slotWeapon`) kept its words, not `slotweapon`. `move_markers` names an element's mark from its
  words (`boltrayGamesPrivacyPolicy`), not `input`. The assistant's guide no longer says to cut a greyed-out twin:
  a dimmed or greyed look is a learned shade, and a slot whose content changes is a spot.
  `try_input` by a toggle's field presses whichever of its looks shows (a lock pressed twice). A press that only
  changed words already there ("Loadout 1" to "Loadout 2") is an answer, not a toast asking a bot state. An input
  that opens the screen above is no longer its way back when several screens open it: Gear details' Replace, whose
  screen's Escape comes back, looped every walk. `crop_pictures` with a marker the screen has, set again by name,
  retakes its shot (a popup is never walked to). `launch_game` launches the game again when its app was stopped
  while the private display stayed up, instead of saying it runs.

- **The settings a bot needs are part of its map**: a button `.keeps(Pictures.QUALITY_HIGH)` (one of its looks,
  taken as Selected when it is none; every look it shows on the way must be one too) is pressed at the run's start, its screen walked to, until it shows that
  look; one that never does stops the run saying which button and why. A popup's button keeps nothing.
- **read_map says a shot of another size than the bot's**: each screen's and look's shot whose file is not
  `Sdk.screen()`'s size is listed under what the map cannot do, to be taken again at the bot's size.
  (The device's density is not recorded yet.)
- **try_input comes back and goes on**: of several inputs in one call, one that leads to a screen mapped already
  is recorded, the game walked back to the screen tried by the map's way, as go_to_screen does, and the next tried.
  The call still stops at a new screen, a popup (its screen's markers show under it), a refused input, or a way back
  that failed, saying which.
- **try_input keeps a screen that changes in place**: an input that changes most of the frame while every marker
  stays where it was, with the same pixels, changes the screen tried in place (a photo mode's zoom), not opening a
  new screen. Only the middle of each marker is compared, so a round button whose corners show the moving ground
  still counts. A panel over part of the screen, or a popup dimming it, still opens one.
- **read_map is quicker**: each screen's markers are matched on every other screen's shot once for the same files,
  all of one shot's in one batch whose pictures match side by side, and a picture with no place is looked for over
  the whole shot once, not twice. A screen's marker is looked for on the other shots near its place, as a run looks
  for it, not over each whole shot: one far from its place tells a run nothing, and so is no longer said as a clash.
  Sword x Staff's 49 screens: 400 s before, 24 s the first time, a few seconds after. The matches are kept in the
  cache folder (`map-audit/`, one file per project) and read back after Studio starts again, so only the shots and
  pictures changed since are matched; a broken file is passed over.
- **Watching a moving thing keeps up with the game**: `crop_pictures`' `moving` and 🗺's ◉ Watch read a game in a
  private display as the live board does, about 40 new frames a second where it read 5. A watch that sees more poses
  than a picture holds says how fast it grabbed.
- **A moving picture is matched coarsely**: its frames and the screen are both shrunk to a quarter and blurred before
  they are compared, in every find and in the watch, so a thing that sways smoothly is a few poses instead of
  dozens (Sword x Staff's plant: 25 poses at full size, 7 shrunk, wrong places at most 0.61) and each search is
  about 16 times cheaper. A still picture keeps every pixel. A watch lets a pose shift by 12 px, as a find does
  around its place, and a picture holds up to 16 frames, which cost about one still picture's search.
  A shaped moving picture (oval, polygon) still skips what its shape cuts away once shrunk, its edge pixels
  included (they scored a polygon-cut plant 0.76 where it shows at 0.9).
- **A watch ends only once its loop has come round**: with several poses kept, frame 1's pose must show again
  after another before the watch stops. A plant whose quick poses all came in its first 0.1 s was cut from 1 s
  of its 1.5 s loop with 3 frames; it now keeps 5.
- **A picture can hold several frames** of a thing that moves (an idle monster, a pulsing highlight):
  `new ImageTemplate("images/plant.png").at(…).frames(4)` reads its file as four frames side by side, and every
  find, click and screen check finds it wherever any frame shows, each at the bot's confidence. A still picture is
  written as before. Cutting one by watching the game comes next.
- **A moving picture is one picture everywhere else too**: thumbnails, previews and screen cards show its first
  frame and the Pictures window says how many it holds; renaming, moving, copying and look-alike checks keep its
  frames; replacing it with a still cut makes it still again; a frame can be added to it (refused when another
  size, the eighth already or nothing new); and a `.bmtemplates` export carries its frame count, so an import
  declares `.frames(n)` again.
- **◉ Watch on 🗺's cut bar**: with one cut drawn or picked, ◉ Watch watches it on the live game until its loop
  repeats, the line saying the seconds, grabs and frames so far, then opens the cut form with its frames as
  thumbnails, each ticked: an unticked frame is dropped, one ticked saves a still picture, ◉ Watch longer watches
  again from the frames kept, and a slow game is warned of. A cut named as a picture the bot has, of its frame size,
  offers "Add as a frame of …", saved as `edit_pictures`' `add_frame` saves it.
- **The assistant cuts a moving thing**: `crop_pictures` with `moving: true` watches the box on the live game until
  its loop comes round (at least 1 s, at most 10 s, 16 poses at most) and saves one picture of its frames, saying how
  many grabs it read and warning when the game gave under 20 a second; a box that never moved is saved still. A
  box that changes, cut without it, is refused with that advice. `edit_pictures`' `add_frame` adds a pose the watch
  missed, cut from the last screenshot at the picture's size and shape.
- **The assistant prefers objects to text**: its guide asks for an icon, arrow or frame as a marker or an input
  before a box of words, which change with the language, the line said and the letters still typing in; text
  only when what comes next depends on it.
- **The assistant sets the bot's screen size**: `setup`'s `set_screen_size` writes `Sdk.screen()`, where until now
  only the first picture cut set it. Pictures and digits cut at the old size are written `.in(old)`, so they still
  scale; the answer says zones and spots are read at the new size. Studio's own control is still to come.
- **A launch after a translator Fix or Undo works**: the private display left behind when Waydroid stopped is closed
  and a new one opened, where `launch_game` said the game was running and ▶ Launch refused.
- **The assistant checks and fixes the emulator**: `setup`'s `emulator_checks` lists the rows the Game dialog shows and
  `fix` runs one's fix in the background (`undo` puts the translator back); the password window still opens on the
  user's desktop. `launch_game` refuses Waydroid missing or its container service down, naming the check and its fix.
- **Emulator checks in the Game dialog and the Waydroid diagnostics window** (`ChecksRow`): each check's mark and what
  was found, Fix on a failure BotMaker repairs (with its progress, and Cancel until the system is being changed), Undo
  while a translator backup is left, and the commands to copy otherwise. Nothing runs until a button is pressed.
- **A run answers Android's own dialogs on an emulator, with nothing mapped by the bot.**
  - "isn't responding" gets Wait. If it shows 3 times, or for a minute, the game is restarted.
  - "keeps stopping" gets Close app, and the game is restarted at once.
  - A permission the game asks gets Allow.
  - Another app's dialog is closed and never restarts the game.
  - Each answer is written to the trace.
- **A run on an emulator keeps other apps off the game.** Do Not Disturb is on while the bot runs and is put back
  as it was when the run ends. Every permission the game asks for is granted before it asks.
- **The app's tree is read reliably on an emulator.**
  - One reader per instance is shared by every tool call. A reader per call kept Android's only UiAutomation, and
    the next read failed.
  - The reader closes after 30 s unused, so a run or another tool can read the tree while Studio stays open.
- **`list_elements` keeps rows short.** A long text is shown on one line, cut at 80 characters, and not repeated
  in its clue. `save_element` accepts the words as listed.
- **`save_element` takes a row the tree holds twice**, such as a permission dialog's title. Before, it refused and
  asked for a kind that could not tell the two rows apart.
- **`read_map` shows an app screen's element marker** (`marker element "User Agreement"`). An element button's
  shot is no longer reported as a picture written inline with no file.
- **The Game dialog's install line** names the game, not its target spec. It sits above its buttons, so their
  labels are no longer cut, and Install is greyed out once the game is installed.
- **Install and update the game from the Game dialog.** Under the picked game, a line says whether it is installed,
  with **Install** and **Update** through its launcher (Steam, Lutris, Heroic, or an Android emulator). An Android
  game comes from BotMaker's APK library, Google Play, APKPure (once you tick **Download from APKPure** and accept
  its warning; asked once) or its store page; **Get Google Play…** shows how to add Google Play to the emulator. A
  file installed with **Install from file…** is kept in the APK library.
- **Android games come from Google Play's own files first.** After the APK library, BotMaker downloads the game from
  Google Play with goopdl, with no Google account and no Google Play on the emulator; the Play app, APKPure and the
  store page come after. The Game dialog's line and `install_game` say which source served the game.
- **The assistant installs games too**: `setup`'s `readiness`, `install_game` (optionally a file the user named) and
  `update_game`, in the background. `launch_game` checks the game first and says the fix (not installed, signed
  out, updating) instead of failing. Some tool descriptions were shortened to stay in budget.
- **More names read like the rest.** A text field's `.submits()` and `.clears()` are `.submitting()` and
  `.clearing()`, its `text()` is `types()` and `typedByBody()` is `isTyped()`; a zone's `anchor()` is
  `anchored()`; `OcrOptions`' `withUpscale(3.0)` and the other `with…` copies are `upscale(3.0)` and so on; a flow
  step's `description()` is `described()` and its `screen()` is `on()`, as the links that set them. The old
  names still compile in this release, deprecated; *Project ▸ Migrate…* rewrites them. The next release removes
  them. A step also answers `isOff()` and `isSwitchable()`.
- A screen's, a button's, a flow card's, the run's and the bot settings' links are written in a fixed order now:
  one Studio writes again after an edit may reorder its links once (`.from(…)` goes last, `.panelOf(…)` after
  `.loads(…)`; a card's `.described(…)` and `.on(…)` come before `.goesHome()`; the run's `.notes(…)` before
  `.home(…)`; the settings' `.maxRetryAttempts(…)` first and the others by name). What it does is unchanged.

### Changed

- Built against botmaker-shared 0.8.0 (was 0.6.1).
- Built against botmaker-session 0.7.0 (was 0.6.1).
- Built against botmaker-studio-api 0.17.0 (was 0.14.1).
- Built against botmaker-plugin-toolkit 0.15.0 (was 0.13.1).
- Built against botmaker-plugin-host 0.12.0.
- Built against botmaker-plugin-basics 0.9.0 (was 0.8.1).
- Built against botmaker-java 0.2.0.

## [1.9.1] — 2026-11-01

- **Four input names now read like the rest.** `.leaves()` is `.leaving()`, `.sometimes()` is `.occasional()`
  (read back by `isOccasional()`, was `comesAndGoes()`), `lock()` is `locked()`, and a tree's `notches()` is
  `wheel()`. The old names still compile in this release, deprecated; Studio's *Project ▸ Migrate…* rewrites them
  with the rules this release ships. The next release removes them.
- `Scroll.drag`'s first parameter is named `drag`, `Element.byHolding`'s `holding`; nothing changes for a bot.
- Studio writes a screen's inputs, scrolls, picks, readouts, elements, zones and launchers as before. The SDK now
  declares them by `@Link` and the factory's own parameter names, and Studio picks the factory that rebuilds
  each value.

## [1.9.0] — 2026-11-01

### Added

- **Android Studio's emulators in the picker**: every AVD is a row, *Android Studio emulator: <name>*, running or not,
  with Start and Stop, and a bot's launch target boots a stopped one. On Linux, a stopped AVD's row says when KVM is
  out of reach: no `/dev/kvm`, or not in the `kvm` group.
- **The assistant maps an app by its tree**: `list_elements` lists what the emulator's tree holds on the screen
  (kind, words, how each is found; never an id or a bound), and `save_element` saves one by its words as 🗺 Screens'
  picker does, a marker starting an empty map. `try_input` presses an element button by its field, found in the
  tree, and a screen told by elements is checked in the tree, so Discovery runs on an app as on a game. A screenshot
  of an app says its tree is read.
- **`Element`, an app's input found in the screen's tree**, a constant of the bot's new `Elements` class
  (`@SdkValue(ELEMENTS)`): `Element.byId("title").text(Texts.BATTERY)`, `Element.byText(Texts.NETWORK)
  .inside(Elements.LIST)`, `Element.byLabel(…)`, `Element.byHolding(…)`, then `.below(…)`, `.index(n)` and
  `.shot(path)`. It says how the input is found, never what kind it is, and holds no position or view class.
  Its words match whatever their case and end marks, but letter for letter: the tree states its text, so `Sound`
  never finds `Round` as OCR's forgiving match would. 🗺 Screens names a picked input with the fewest clues that find only it: its
  id, its id and words, inside its list, below a neighbour, then as a repeated input when it is one of a list's
  copies, its index only as the last resort.
- **A screen's inputs, markers, readouts and lists can be elements**: `Button.of(Elements.SOUND)`,
  `Setup.elements(List.of(Elements.LIST))`, `Readout.element(Elements.VOLUME)` and a `Scroll`'s `.in(Elements.LIST)`.
  A run finds them in the app's tree, read once per frame and shared by every check on it, and taps an input at
  the centre of its bounds. Greyed out and picked are read from the tree (`enabled`, `selected`, `checked`), so
  no look is cut for them; a readout gives the node's text exactly, or its label for an image. A repeated element
  input's copies are ordered by their bounds, as pictures' are by place. A list scrolls from its own middle until
  the input shows, and stops when a scroll shows nothing new. One screen mixes element and picture inputs freely.
  The run stops, saying why, when an element input that is not repeated matches two inputs (pick it again, or
  mark it repeated) or when the target shows no tree (a game window).
- **Pick an app's inputs on a frozen frame in 🗺 Screens.** On an emulator, ❄ Freeze also reads the app's tree, and
  reads it again while the screen moves; a list beside the frame says what it found (*Found on Settings: 15 inputs,
  1 text, 2 lists*), one row per input, text and scrolling list, each its kind and words (*Button "Battery"*), never
  an id. The pointer outlines the node under it on the frame, and a click picks the row of the input it is in; a row
  picked is outlined and says how it is found, with a warning when that is by words a translated app changes or by
  its place. Tick several rows and ✓ Save them together, each as a button, a marker or a readout of the screen
  picked: each becomes a constant of `Elements` with a picture of it under `elements/`, the list it is inside saved
  first, and a constant the bot holds with the same clues is used, never saved twice. A game window's frame says it
  has no tree: ✂ Cut is the way there, as before.

- 🗺 Screens opens screens as tabs, after *Graph*. A screen you open goes into one *italic* tab that the next one
  replaces, so tabs stay few; edit the screen or double-click its tab to keep it. Inputs never get a tab. A bar above
  the shot reaches another screen without going back to the graph: ◀ ▶ through the screens you looked at, a list of
  every screen, the screens this one's ways lead to, and the last 5 you visited.
- The SDK's files live in its own folder of the resources, `plugins/com_github_botmakerdev/botmaker_sdk/`, and the
  Java names them short: `new ImageTemplate("images/ore.png")`, `new DigitSet("digits/gold")`. A run looks for a
  path in that folder first, then at the resources' root, on disk and on the classpath, whichever way it is written,
  so a bot written the old way keeps running. A project with the SDK's files at its root asks once a session to move
  them (Move / Not now): the files move, then every picture's and digit set's path is written short, one ↶ step.

- The flow canvas's cards, ports and arrows have accessible names (`card Start`, `port Start DONE`, `arrow Start
  DONE → Idle`), which screen readers and Studio's `ui` driver read.
- A map made before shots were named in the Java gets them back: the first time 🗺 Screens opens it in a Studio
  session, each screen that names no shot while `screens/<CONSTANT>.png` is there and no other screen names that
  file has it written into its setup, and each look likewise with `screens/<CONSTANT>@<look>.png`, all in one step
  ↶ takes back.

### Changed

- The sample bot's holders are in `plugins/com_github_botmakerdev/botmaker_sdk/`, where Studio writes them, not
  in `plugins/sdk/`. The flow editor's refusal no longer says the `Sdk` class must be in `plugins/sdk/`: Studio
  finds it by its `@SdkValue` marks.

- The Screen map's *Save*, the Picture manager's *Replace*, *Export* and *Import*, and the VM setup's *Choose the
  .iso…* ask Studio for their file chooser (`Dialogs`), so Studio's `ui choose` can answer them. *Save* and
  *Export* use `Dialogs.saveFile`, so this SDK needs a Studio whose contract has it; an older Studio refuses
  to load it and says to update Studio.
- The sample bot's `@Param` drops `min` (2026-10-29): the contract's `@Param` describes the field only.
- **On Linux the 🎮 Game dialog lists Lutris alone** (2026-10-29): Lutris runs native, Steam, Epic, GOG and Windows
  games, and a game it runs through Steam is picked as `steam:<appid>`, the target a bot written on Windows
  lists. *Add a Windows program…* (Faugus) is replaced by *Add a game in Lutris…*, which opens Lutris; the list
  is read again when the dialog is focused. A Heroic, Faugus, Bottles or link target is refused on Linux with
  "add the game to Lutris, then pick it again"; a bot listing several launchers takes its first that runs.

### Fixed

- A screen reads as its name in a run's trace: `[Navigate] to(Options)`, no longer
  `to(…Screens$Options@480e5c3b)`. It is the class's name, so the trace never builds the setup.
- Screens on TrackMania, Hades II and Ubisoft Connect (2026-10-30):
  - a launch whose launcher runs in another private display asks *Close it and launch* instead of failing with no
    window; the session's id rides in the run's hand-off, so a reloaded plugin rejoins its own display;
  - `read_map` says when a screen's marker also shows on another screen's shot (Hades II's Options skull on Save
    slots), where it said "Nothing the map cannot do";
  - a walk waits for the button it presses next, up to the way's time: Hades II's title shows its logo before its
    menu fades in, and *Options* was missed on the frame the walk planned from;
  - a scroll over an untried button retypes its field to a `Strip` ("could not write that value (Strip) as Button",
    Ubisoft Connect's library);
  - `set_launch_target` takes `lutris:<gameId>`.
- The assistant's *launch game* after the bot's launch target changed no longer answers that the new game is "running
  already" while the private display still runs the old one: the display remembers what it was brought up for, and
  one running another target is closed and the new target launched.
- Reloading the SDK (a local build, or another version) no longer leaves an open 🗺 Screens window running the old
  copy's code, which threw on every run and on its keys: the window stops following and says its project is closed.
- The assistant's *list windows* lists the private display's windows first when the game runs in one, and *set
  capture source* finds the game's window there: they read the desktop only, where the game is not.
- A plugin reloaded in place joins the private display its old copy launched through a store launcher: the display
  was offered by the launcher's first window, which closes once the game's opens.
- The Screens window says "Reading the map…" until the map is read, not "No map yet" with a field to name the first
  screen (2026-10-30).

## [1.8.0] — 2026-10-28

### Added

- **`plugin/Migrations`, the SDK's own `@Migrate` rules** (empty for now). Removing or reshaping an `api`
  element takes two releases: one keeps it `@Deprecated(forRemoval = true)` with its rule here, and Studio reads
  the rule from the SDK's sources jar and rewrites a bot's uses; the next deletes both.

### Changed

- **`SdkPlugin` names every surface by its holder class** (contract 0.13.0): `SdkTypes`, `FlowTypes`,
  `ScreenTypes`, `CaptureTypes` and `SettingsTypes` are `TypeHolder`s listing their declarations, `SdkValues` a
  `ValueHolder`, `SdkEditors`, `SdkToolbarItems`, `SdkRunOverlay` and `SdkOverlay` their surfaces' holders, and the
  assistant's tools `SdkAssistant`. What it did on opening and closing a project are the `onProjectOpened` and
  `onProjectClosing` steps. `SdkPluginSurfaceTest` holds every holder to listing every field.
- **The toolbar buttons read in one order** (contract 0.13.0, toolbar groups gone): the game, 📋 Project Setup,
  🎯 Capture Source, ⚙ Bot Settings, 🔀 Activity Flow, 🗺 Screens, 🖼 Manage Pictures, ✂ Capture Templates and
  🎮 Pilot, on the SDK's own tab of Studio's bar. ⌖ Point bot here and ✂ Picture of this stay in the overlay
  editor's Actions row.
- The plugin half's warnings (the Remote Pilot, capture, the picture library) go to the open project's plugin
  log, `StudioServices.log()`, through `SdkLog`, instead of standard error.
- The jar carries this changelog as `META-INF/botmaker/changelog.md` (was `whats-new.md`), where Studio reads every
  plugin's, and an icon (`META-INF/botmaker/icon.png`) shown beside *BotMaker SDK* in Plugins & Libraries.
- The SDK says it is a Studio plugin in its pom (`botmaker.plugin`, kept in the published pom), not in a
  `META-INF/services` file; Studio knows it by its coordinate and shows the pom's name, *BotMaker SDK*.
  `SdkPlugin.ID` and `SdkPlugin.NAME` are gone. Needs a Studio on contract 0.13.

## [1.7.1] — 2026-10-25

### Fixed

- **A launch choice names its game** (2026-10-25): the toolbar's 🎮 and the Run window's *First available here*
  say the game's name from the last game scan, not its id (`heroic:43d4ef20…`), and ▶ Launch beside a long choice
  is no longer cut to "...".

## [1.7.0] — 2026-10-25

### Added

- **The Run window says whether the game is ready** (`plugin.launch.GameReady`, the plugin's `Readiness`): "Ready
  — game window found" when the bot's capture window is open, else what the game's launcher says: ready to
  start with the bot, an update pending or running, signed out, or not installed.

- **CI's plugin gate is named for the catalog** ("Plugin gate (the checks the catalog runs)"): the plugin registry
  became `botmaker-catalog`. Nothing changes for a bot.

- **A sample bot is compiled by the SDK's own tests** (`SampleBotCompileTest`, sources in
  `src/test/resources/samplebot`): three activities, a flow, the run's values, and one use of each kind of map
  input, readout and screen setup. An `api.*` change that breaks a bot now fails `mvn test` here, in place of
  building the gamebot template. The javadoc examples say `MyBot::goHome` instead of `Gamebot::goHome`.
- **A screen's shot is named in its Java**: `Setup.shot("screens/HOME.png")`, and `ScreenVariant.shot(…)` for a
  look. 🗺 writes it with the first shot it takes, so renaming a screen, in 🗺, in Studio or in your IDE, keeps its
  shot. A map made before shows each screen's marker until its shot is taken again (❄ Freeze, or the next walk there).
- **Renaming a screen renames its constant and class**: 🗺's *Rename* and edit_map's rename turn
  `Screens.FAVORED_WAR_MACHINES_2` into `Screens.FORGE` along with its name, every use with it, as one ↶ step.
  Studio's own rename works on a screen's constant too.
- **🗺 reads the map less**: an edit that leaves `Screens.java` and the files beside it as they were, or an undo back
  to them, no longer reads the whole map again. A long `setup()` chain is written one call per line.
- **🗺 Activities on the map.** A flow card can say the screen its activity works on:
  `Flow.activity(Tavern.class, Tavern::body).on(Screens.TAVERN)`.
  - That screen's card on 🗺 shows a `⚙ Tavern` pill.
  - A step that gets stuck walks back to that screen before it runs once more.
  - In `Tavern::body`, the input picker lists TAVERN first.
- **⏺ Record into <activity>**, on 🗺's Live board. Pick an activity, then drive the game. Each action is written
  at the end of that activity's body, before its `return`:
  - a click or drag on a known input becomes `Navigate.press(Screens.X.field);`;
  - a key that is one of the screen's hotkeys is recorded the same way;
  - a field the body types into asks for the text, then becomes `Navigate.type(Screens.X.field, "…");`;
  - 🧭 Go here, once it arrives, becomes `Navigate.to(Screens.X);`.

  Studio writes each line, and ↶ takes it back. *Record: A · input → B* still writes the map's ways.

- **🗺 Screens by hand, smoother**:
  - A screen clicked on the graph shows big on the Screen tab at once. The side panel no longer repeats its shot;
    folding what is below a screen moved to the card's right-click menu.
  - **▶▶ Next untried** in the toolbar picks the next input to try, as Discovery goes, and shows it big.
  - The side panel and the input editors are parts that fold, each with a line saying what it is for. Only those
    the input's kind needs open at first; each stays as you left it. ＋ Hotkey, ＋ Strip and ＋ Tree moved into
    ⋯ Screen.
  - The cut form asks first what a cut is for: it tells the screen, it acts, or it reads or fixes. Each cut gets a
    suggested name, from the words OCR reads on it, else `<screen>_<kind>_<n>`.
  - A ▶ Try that opens a new screen shows that screen big and starts cutting its marker.
  - An empty map says where to start: ● Live, then ❄ Freeze on the game's first screen.

- **Text fields on the map**: a button that types once clicked, `Button.of(Pictures.SEARCH).types(Texts.GUILD)`,
  `.clears()` and `.submits()`. Its text is a constant of the bot's new `Texts` class (`Words.of("Dragons")`), so
  `Navigate.to` walks through it typing it; `.typed()` leaves the text to the body, `Navigate.type(Screens.GUILD.search,
  guildName)`, usually from a `@Param`, and a walk that needs it ends NOT_NOW saying so. 🗺 Screens' input panel has a
  *Text field* section (its text, Clear first, Enter after), which adds the `Texts` constant; edit_map's set_input
  takes `types`, `submits` and `clears`; try_input types the field's text after the click.
- **Words on the map**: a screen told by text it shows, `Setup.texts(List.of(Caption.of(Texts.SETTINGS,
  Zones.TITLE)))`, read by OCR in the zone only once its pictures say it may be that screen; and a button known by its
  words, `TextButton.of(Caption.of(Texts.CLAIM, Zones.QUESTS))`, clicked on the line that reads them. A line matches when
  it is the whole words, case-blind, a misread letter forgiven in 5 to 8 letters and two past (`Claim` is never
  `Claimed`). 🗺 Screens' cut form has *Words that tell it* and *A button known by its words*, the words read off the
  cut to start with; the panel lists a screen's words with ✕; edit_map has `add_text` and `remove_text`; try_input and
  ▶ Try press a text button where a fresh look reads it.
- **Readouts and results on the map**: a screen reads what it shows, a field beside its inputs, `public final
  Readout gold = Readout.digits(Zones.GOLD, Digits.GOLD);` or `Readout.text(Zones.HERO_NAME)`, read from a body by
  `Navigate.read(Screens.HOME.gold)` or `Navigate.number(…)` while the game shows that screen. A readout marked
  `.subject()` names which one its screen shows, `Navigate.subject(Screens.HERO)`. How a fight ends is two screens
  `.after(BATTLE)`, Victory and Defeat, and `Navigate.next(Screens.BATTLE)` waits for whichever shows, so a body no
  longer waits on pictures by hand. 🗺 Screens' cut form has *read on this screen* (and *names which one it shows*)
  on a zone or digits cut; read_map lists a screen's readouts and every screen that follows it on its own.
- **Walks timed by the screens' own times**: ▶ Try and try_input write how long the screen an input opens took to
  show, `.takes(Duration.ofMillis(800))`. A walk takes the quickest path by those times rather than the one of
  fewest steps, and gives each step twice its screen's time (at least 2 s) instead of a fixed 10 s; read_map says
  each measured time. A map with no time measured walks as before.
- **Tabs and looks' shots on the map**: a tab is a screen told by its tab button picked, `Setup.named("Gear")
  .from(HERO.gearTab).tab()` with a `State.SELECTED` look on the button, so it needs no marker of its own; a walk
  presses a sibling tab directly and takes any tab as the screen it is in. Mark one from 🗺 Screens' ⋯ (*A tab of …*)
  or edit_map's `set_kind tab`. A frame showing a screen's look (Halloween) is that look's own shot, and the panel's
  *Look* picker shows the screen in it: its shot on the panel, the board and the card, and only the inputs that look
  shows.
- **Places, spots and grids on the map**: a button found only where it sits from a picture or words,
  `Button.of(Pictures.CLAIM).repeated().place(Place.rightOf(Caption.of(Texts.DAILY, Zones.QUESTS)))`, or picked so
  from a body, `Pick.at(Place.below(Pictures.EVENT_HEADER))` (`above`, `below`, `leftOf`, `rightOf`, `nearest`,
  `between`); none there presses nothing. A button with no picture of its own, `Button.beside(Pictures.AVATAR_FRAME,
  2, 0)`, is pressed at an offset from its anchor in the anchor's size, only when the anchor is found; `.grid(Grid.of(3,
  5, 1.2, 1.2))` makes it an inventory's cells, `Pick.cell(2, 3)` one of them. Both follow the anchor when the frame
  is scaled. 🗺 Screens' cut form has *A spot beside a picture, or its grid*, and the input panel a *Where* section;
  edit_map has `add_spot`, and set_input takes `side`, `anchor` and `other`.
- **Drags on the map**: a button pressed, moved and let go, `Button.of(Pictures.CARD).dragsOnto(Pictures.SLOT)` or
  `.dragsInto(Zones.SLIDER_END)` (a swipe on a phone), `.dragTime(Duration)` (400 ms else). The drop is looked for on
  the frame the button is found on; a picture drop not there leaves it unpressed, ABSENT saying so. 🗺 Screens' input
  panel has a *Drag* section (a picture or a zone, and the time); edit_map's set_input takes `dragOnto`, `dragInto`
  and `dragMs`; try_input drags as a run does.

- **Buttons on the map can be double-clicked, right-clicked, held or hovered**: `Button.of(P).gesture(Gesture.DOUBLE)`,
  `.hold(Duration.ofSeconds(2))`; a button that says nothing is still clicked. **Hotkeys take keys together or held**:
  `Hotkey.of(Combo.of(Key.CTRL, Key.S))`; `Hotkey.of(Key.Q)` reads as before. 🗺 Screens' input panel sets a button's
  *Pressed by* (and the hold's time) and a hotkey's Ctrl/Shift/Alt/Meta and hold; the cut form picks the gesture as
  the button is cut; edit_map's set_input takes `gesture` and `holdMs`; try_input and ▶ Try press the button or keys
  as a run does. An emulator takes a tap, a double tap and a long press.
- **A screen's markers are boxed on 🗺 Screens**: on its shot (board and panel) and over the live game, in a colour
  no input uses, under the inputs and not clickable, so what tells the screen shows beside what acts on it.
- **A game is checked ready before it launches**: a run waits while Steam downloads the game (a trace line each
  minute, 30 min at most) and stops with the reason when the game isn't installed or Steam is signed out, instead of
  a launch that Steam turns into a dialog nobody answers. Studio's ▶ Launch and Launch and pick wait the same,
  offer to open Steam to sign in, and offer Steam's install dialog; the Runner's game pick offers *install in
  Steam…* for a listed game this computer lacks.
- **🎮 Game lists more launchers**: Bottles programs (`bottles:`), Steam's non-Steam shortcuts, and on Windows
  the Start menu's apps and Store apps, Ubisoft Connect and Battle.net games (`url:`), and itch games. A bot lists
  and launches each like any other game (`LaunchTarget.Bottles`, `LaunchTarget.Link`).

### Removed

- **The macro recorder's leftovers**: the `@Records` marks on `Mouse`, `Keyboard`, `Wait`, `ImageClicker` and
  `ImageWaiter`, and `PictureAt`, the picture under a recorded click. Studio's ⏺ Record was already gone, and it
  wrote raw clicks at a spot.

### Fixed

- **🗺 Screens' live board lists no windows per frame**: a game window named by its class was found among every
  window twice a frame (about 9 ms each on a desktop of 12 windows). The window is now found once a second on a
  thread of its own, and a frame reads it straight. The board's line also says what drawing a frame takes,
  "N fps, M ms a read, D ms a draw", and which of the two is the limit.
- **🗺 Screens' live board reads a window through shared memory**:
  - The window's grab (shared's `grabWindow`) stays open while the same window is found.
  - It writes each frame straight into the back one of the board's two images, and the two swap on a show.
  - A frame is no longer turned into a `BufferedImage` and copied twice; ❄ Freeze copies the frame shown.
  - A game window's read drops from about 20 ms to 2–5 ms.
  - A game on a private display is read through its display agent's grab too, the frames in a file both processes
    map; before, each frame came down the agent's pipe.
- **🗺 Screens' live board reads and draws apart, up to 60 fps**:
  - The game is read on a thread of its own, paced on the clock at up to 60 frames a second.
  - The board draws on JavaFX's own pulse, only when a new frame came; no `runLater` per frame.
  - Four images in turn: the read never waits for a frame being drawn, nor writes one the render thread may still be
    uploading, and a frame not drawn in time is replaced by the next, never queued.
  - The line says both rates: "R fps read, S shown, M ms a read, D ms a draw".
- **🗺 Screens picks an input without drawing the panel again**:
  - A box clicked on a shot, or an input's line in the outline, now restyles the boxes on the panel's shot and the
    board, and swaps the picked input's part of the panel.
  - Before, each pick read every picture's cut again, rebuilt the whole panel and both shots, and matched the
    screen's pictures over its shot again. A part picked before is kept until the panel is drawn again.
  - Rows, stages and cuts are read once per read of the map and history step; cuts again when a picture is rewritten.
  - The screen's pictures are matched over its shot again only when the screen, a cut or a file changed.
  - The 1.5 s poll states the shots and pictures off the FX thread, and draws only when one was rewritten.
  - Each draw writes its time to the log, `map panel: HOME drawn in 12.3 ms (cuts …, board …, panel …)` or
    `… picked buy in …`.
- **🗺 Screens pans, zooms and drops a card without stalling**:
  - A card dropped is read back from `Screens.java` off the FX thread; the read held it 300 to 900 ms.
  - A read that only moved cards pins them on the canvas as they are; before, every card was built again.
  - Scrolling no longer asks whether the tree should turn: only a resize does.
  - The canvas's own changes (grid, link paths, scaling while moving) are in the toolkit's changelog.
- **🗺 Screens shows the work, not a tree, laid out by ELK** (`plugin.map.ElkLayout`):
  - The map is laid out by ELK's layered algorithm, in ranks from the first screen, by every way between screens,
    not by the entrances alone. The entrances weigh most, so they set the ranks, and each rank is ordered to cross
    fewer ways.
  - Every way is routed by ELK too, square and clear of the cards. A way back runs back against the entrances
    instead of wrapping around the whole map, and two ways between the same screens each have their own path.
  - A card moved by hand keeps its ways routed by the canvas, as before. So do the ways to and from popups.
  - Popups, and screens no way reaches, are packed beside the rest.
  - The map still turns to fit the window, folds the screens a screen's entrances open, and keeps cards moved by
    hand. Should ELK fail on a map, the toolkit's layered layout places it instead.
  - A layout costs 55 to 75 ms both ways on a map of 45 screens and 160 ways, so the same cards and ways are not
    laid out again on a redraw, and ELK is warmed off the FX thread as the window opens.
  - **The SDK depends on ELK 0.12.0 at `compile`**, with EMF, Xbase's runtime library and Guava (pinned
    33.7.2-jre). Every bot carries about 8.5 MB more: the user's call (2026-10-22).
- **🗺 Screens' links in focus** (`ScreenMap`, the toolkit's `GraphCanvas.setFocusLinks`):
  - At rest the entrances are drawn full, with their chips; the other ways are faint, without theirs.
  - The screen under the pointer, or else the screen picked (a click, the outline, a search hit), lights every way
    in and out of it, chips included, over the rest, which go faint, entrances too.
  - **⇄ All links** in the toolbar draws every way in full, as before; this computer remembers it, off at first.
- **The assistant's guide says Discovery is breadth first**: it still said to finish each opened screen before the
  next input (the order before 2026-10-16). The guide, crop_pictures' fields and try_input's description are
  shorter, 43 484 → 40 752 characters, leaving room under `SdkToolBudgetTest`'s 43 500.
- **A game a place can't start is greyed, with why** (`SessionBootstrap.placeRefusal`): the Runner's game choice
  greys the games the bot's "Run the game in" can't start ("can't run in the game VM" for Lutris on Windows), and
  Launch and pick greys each place by the game, with the reason as its tooltip. It reads the system, the installed
  programs and the VM's launch rules, never a launcher open now; `docs/display-pipeline.md` §2 has the matrix.
- **An emulator source looks its instance up once per two seconds**: `EmulatorSource` asks a scan at most 2 s old
  (`Platforms.recent`) instead of running every product's tools on each capture while the emulator boots, and
  asks afresh before it launches one.
- "Project default" and "Whole desktop" are named once (`CaptureLabels`), and `CaptureSource`'s javadoc names its
  fourth surface, an emulator or phone.
- **The game dialog opens on the last list it found**: `GameCatalog.scan` saves what it lists to
  `<cache>/games.json`, and the dialog shows it at once, then scans in the background. Only a game added, removed or
  renamed changes the grid; every other tile stays as it was. The Runner's "not installed" reads the saved list
  until a scan answers. A file of another version, or one that doesn't read, counts as none.
- **"Close it and launch" closes the launcher in the way**: for a Lutris game on the Steam runner that is Steam.

### Changed

- **A launcher open on the desktop is closed on request, and a run never falls back to it.** ▶ Launch, Launch and
  pick and the assistant's private launch ask "Steam is open on your desktop: close it and launch?" and close it.
  A bot run whose settings say a private display stops with the reason when the launcher is open, the display
  doesn't come up or the game opens no window there, instead of starting the game on the desktop.
- **A plugged-in phone shows up.** 🎯 Capture Source, 🎮 Game and the emulator picker start the adb server as they
  open, then list again: with no server running, a phone on a cable was simply missing. Capture Source has a
  Phones section, each phone saying where it stands ("Allow USB debugging on the phone", offline, not connected)
  with ＋ Connect a phone…; 🎮 Game lists a phone whose apps haven't been read yet, with what it waits on.
- **The bot's games and the runner's pick are two parameters.** `Sdk.launchTargets` is the games the bot's author
  supports, shown in the Parameters window only; the new `Sdk.launchTarget` (`LaunchChoice`, `SdkValue.Id.LAUNCH_TARGET`)
  is the one the person running the bot picks in the Runner, among the author's games this computer's system can
  start, a game this computer lacks greyed "(not installed)". A run starts the pick, else the first available. A bot
  without `launchTarget` has it written when Studio binds the SDK.
- **🎮 Game no longer grows the list.** A pick goes first in `launchTargets` and is held once, however it was
  spelled; the dialog shows the bot's games as pills, each with a ✕ to remove it. Every tile carries its launcher's
  badge, and the header, the pills and the Runner say what launches it (`Hades II · Steam game 1145350`).
- **Capture follows an emulator or phone app.** Picking an `emu-app:` game, in 🎮 Game, an emulator block or the
  Runner, also points `Sdk.captureSource` at its device. Any other game's window is picked once it is up.
- **🎯 Capture Source ▸ ▶ Launch and pick…** starts the game this computer launches, on this desktop, in a private
  display or in the game VM, lists the windows it opens and recommends the game's: new, not the launcher's own
  (Steam, Heroic), the biggest. A pick saves the window by its class, and its title only when the class is generic.
- **A phone is saved by its serial.** Pickers write `CaptureSource.emulator("R58M…")` and `emu-app:<pkg>@R58M…` for
  a phone instead of its model name, which the adb server reports only once USB debugging is allowed. A bot that
  saved the name still finds the phone; an emulator is still saved by its name.

- **`SdkValues` fields are typed by shape**: `ManagedMethod<Run> RUN`, `ManagedParam<Flow> FLOW`,
  `ManagedOpenSet.EnumGroups<Outcome> ACTIVITIES`, `ManagedClasses<Screen> SCREEN_MAP` and so on, for contract
  0.11.0's sealed `ManagedValue`. `ACTIVITIES` is declared with `ofEnumGroups`. A bot sees no change.
- **The vision results are declared by their methods.** `Vision.lastMatch()`, `Matches.none()`,
  `Vision.lastColorMatch()` and `Text.lastMatch()` carry `@Fills`, and the host draws the pill; `SdkTypes`'
  `MATCH_RESULT`, `MATCHES`, `COLOR_MATCH`, `TEXT_MATCH` and `ResultEditors` are gone. A bot sees no change.
- **Declarations trimmed**: `OcrOptions.defaults()` and its nine withers are one call (`SdkTypes.OCR_CHAIN`); the
  geometry editors ask the host for their declaration (`GeometryEditors::point`); `SdkRunOverlay.PART`. The
  precision chains stay one per wither: a chain on a constant (`Precision.TIGHT.minArea(400)`) does not end at a
  factory call, which a wither chain needs.

### Added

- **The start screen, and screens that follow on their own.** `Setup.start()` marks the screen the game opens on,
  its loading screen: it has no way in, and the map's root is it. `.after(LOADING)` (`Way.onItsOwn`) is a way in
  with no input: Home shows by itself once loading is done, and so does the screen after a transition (Battle
  `.after(ENTERING_BATTLE)`, Entering battle opened by Map's Fight). A walk presses nothing on such a way: it waits
  for the next screen, up to the screen it follows' `.loads(Duration)` (60 s by default), and a screen still
  shown then ends it stuck: "Stuck loading on Loading: Home did not show in 60 s", server or connection trouble. A
  transition the game shows too briefly to see is passed, and a game just opened, showing nothing of the map yet,
  is waited for as long as its start screen loads.
  - **🗺 Screens**: New screen… offers "None: the game opens on it"; ⋯ Screen has Start screen and The next screen
    shows within…; Ways in has ＋ After a screen, on its own…. The card says "start screen", the outline puts a
    screen that follows another on its own next to it, and read_map says who follows whom and in how long.
  - **edit_map**: `set_kind` `start` (a new start screen when none is called so), and `add_way` with no input, given
    `seconds`. `remove_way` from that screen with no input takes it off.
- **Panels.** `Setup.named("Upgrade").panelOf(HOME).from(HOME.upgrade)` says, in the code, that Upgrade is shown
  inside Home: a screen of its own, walked as any screen Home opens, and found over Home while Home's markers still
  show, however it is opened. Its class stays beside Home's in `Screens` (`HomeUpgrade`, `Screens.HOME_UPGRADE`).
  ⋯ Screen ▸ A panel of Home marks it; its card, the outline and read_map say "panel of Home".
- **🗺 Screens' outline folds, and lists the screens shot last.** ⊟ Collapse all and ⊞ Expand all shut or open every
  line; Inputs that open a screen folds away each input tried that opened nothing (All inputs shows them again).
  Recent, at the top, lists the 10 screens whose shot was taken last, the newest first, and moves as a shot is
  retaken.
- **🗺 Screens makes a strip or a tree as an input.** ＋ Strip… and ＋ Tree…, beside ＋ Hotkey…, tick the screen's
  buttons in no strip or tree, in order, and say how it scrolls (the wheel by some notches, or a drag; a tree may
  also fit on the screen). In the cut form, every cut marked a new strip makes one strip, in order, and every cut
  marked a new tree one tree (before, each made its own); with several cuts, *Buttons → one new strip* and
  *Buttons → one new tree* mark them all at once.

### Changed

- **The plugin's types and managed values are named by their classes**: `.types(SdkTypes.class, FlowTypes.class,
  ScreenTypes.class, CaptureTypes.class, SettingsTypes.class)` and `.values(SdkValues.class)`. `SdkTypes.ALL`,
  `SdkTypes.PARTS`, `SdkValues.ALL` and each part holder's `ALL` are gone; a new type, shape or value is its
  field. The type menu keeps its order; `managedValues()` now lists `CAPTURE` where it is declared, after
  `LAUNCH_TARGETS`. Needs the contract's next release.
- **🗺 Screens' live feed and the `Screens.java` tab no longer freeze Studio.** The map is read once and kept until
  the bot's code changes (a history step, a write, `Screens.java` changed on disk): a map of fifty screens took
  300–900 ms on the FX thread, and the feed read it every second, each card at each draw.
- **edit_map's `popup` and `start` are one action, `set_kind`**, `as` `screen`, `popup`, `start` or `panel`.
  `screen` takes whichever mark the screen had off.
- **🗺 Screens goes full screen, and its live game runs at about 30 frames a second.** ☰ Outline and ▤ Panel hide
  either side, and this computer remembers which; ⛶ or F11 makes the window full screen (Esc leaves it). ● Live
  reads the game every 33 ms, not 125, and draws each frame into the same image; the line under the board says how
  many frames a second it draws and what a read of the game takes, "the capture is the limit" when a read takes
  longer than a frame. ❄ Freeze still keeps the frame lossless.
- **🗺 Screens' cuts close, move and say why.**
  - **A free shape** closes on a click on its first corner (drawn as a ring), on ✓ Close shape, a double-click or
    Enter. The line under the board says how.
  - **A drawn cut** is picked by a click (on its number, for a free shape): a drag moves it, its corners resize a
    box or an oval, and Delete or ✕ Take it off removes it.
  - **A save says what it answered** on the board itself, red when refused. A refused cut stays drawn to fix and
    save again, and the cuts that saved are dropped.
  - **The cut form and New screen** open again with the reason at the top instead of closing silently.
- **🗺 Screens' ❄ Freeze names a new screen first.** A frame that shows no screen of the map offers New screen…
  first; once it is written, the frame is that screen's and cutting starts on it, its marker first, so the cut form
  offers it. New screen from here… on a known screen does the same.

### Fixed

- **🎮 Game shows the game just picked.** The dialog remembered the pick before writing it, so the toolbar
  relabelled from the old first launcher; it remembers after the write now, and a refused pick is not remembered.

## [1.6.0] — 2026-10-23

### Added

- **CI's plugin gate is named for the catalog** ("Plugin gate (the checks the catalog runs)"): the plugin registry
  became `botmaker-catalog`. Nothing changes for a bot.

- **A sample bot is compiled by the SDK's own tests** (`SampleBotCompileTest`, sources in
  `src/test/resources/samplebot`): three activities, a flow, the run's values, and one use of each kind of map
  input, readout and screen setup. An `api.*` change that breaks a bot now fails `mvn test` here, in place of
  building the gamebot template. The javadoc examples say `MyBot::goHome` instead of `Gamebot::goHome`.
- **A screen's shot is named in its Java**: `Setup.shot("screens/HOME.png")`, and `ScreenVariant.shot(…)` for a
  look. 🗺 writes it with the first shot it takes, so renaming a screen, in 🗺, in Studio or in your IDE, keeps its
  shot. A map made before shows each screen's marker until its shot is taken again (❄ Freeze, or the next walk there).
- **Renaming a screen renames its constant and class**: 🗺's *Rename* and edit_map's rename turn
  `Screens.FAVORED_WAR_MACHINES_2` into `Screens.FORGE` along with its name, every use with it, as one ↶ step.
  Studio's own rename works on a screen's constant too.
- **🗺 reads the map less**: an edit that leaves `Screens.java` and the files beside it as they were, or an undo back
  to them, no longer reads the whole map again. A long `setup()` chain is written one call per line.
- **🗺 Activities on the map.** A flow card can say the screen its activity works on:
  `Flow.activity(Tavern.class, Tavern::body).on(Screens.TAVERN)`.
  - That screen's card on 🗺 shows a `⚙ Tavern` pill.
  - A step that gets stuck walks back to that screen before it runs once more.
  - In `Tavern::body`, the input picker lists TAVERN first.
- **⏺ Record into <activity>**, on 🗺's Live board. Pick an activity, then drive the game. Each action is written
  at the end of that activity's body, before its `return`:
  - a click or drag on a known input becomes `Navigate.press(Screens.X.field);`;
  - a key that is one of the screen's hotkeys is recorded the same way;
  - a field the body types into asks for the text, then becomes `Navigate.type(Screens.X.field, "…");`;
  - 🧭 Go here, once it arrives, becomes `Navigate.to(Screens.X);`.

  Studio writes each line, and ↶ takes it back. *Record: A · input → B* still writes the map's ways.

- **🗺 Screens by hand, smoother**:
  - A screen clicked on the graph shows big on the Screen tab at once. The side panel no longer repeats its shot;
    folding what is below a screen moved to the card's right-click menu.
  - **▶▶ Next untried** in the toolbar picks the next input to try, as Discovery goes, and shows it big.
  - The side panel and the input editors are parts that fold, each with a line saying what it is for. Only those
    the input's kind needs open at first; each stays as you left it. ＋ Hotkey, ＋ Strip and ＋ Tree moved into
    ⋯ Screen.
  - The cut form asks first what a cut is for: it tells the screen, it acts, or it reads or fixes. Each cut gets a
    suggested name, from the words OCR reads on it, else `<screen>_<kind>_<n>`.
  - A ▶ Try that opens a new screen shows that screen big and starts cutting its marker.
  - An empty map says where to start: ● Live, then ❄ Freeze on the game's first screen.

- **Text fields on the map**: a button that types once clicked, `Button.of(Pictures.SEARCH).types(Texts.GUILD)`,
  `.clears()` and `.submits()`. Its text is a constant of the bot's new `Texts` class (`Words.of("Dragons")`), so
  `Navigate.to` walks through it typing it; `.typed()` leaves the text to the body, `Navigate.type(Screens.GUILD.search,
  guildName)`, usually from a `@Param`, and a walk that needs it ends NOT_NOW saying so. 🗺 Screens' input panel has a
  *Text field* section (its text, Clear first, Enter after), which adds the `Texts` constant; edit_map's set_input
  takes `types`, `submits` and `clears`; try_input types the field's text after the click.
- **Words on the map**: a screen told by text it shows, `Setup.texts(List.of(Caption.of(Texts.SETTINGS,
  Zones.TITLE)))`, read by OCR in the zone only once its pictures say it may be that screen; and a button known by its
  words, `TextButton.of(Caption.of(Texts.CLAIM, Zones.QUESTS))`, clicked on the line that reads them. A line matches when
  it is the whole words, case-blind, a misread letter forgiven in 5 to 8 letters and two past (`Claim` is never
  `Claimed`). 🗺 Screens' cut form has *Words that tell it* and *A button known by its words*, the words read off the
  cut to start with; the panel lists a screen's words with ✕; edit_map has `add_text` and `remove_text`; try_input and
  ▶ Try press a text button where a fresh look reads it.
- **Readouts and results on the map**: a screen reads what it shows, a field beside its inputs, `public final
  Readout gold = Readout.digits(Zones.GOLD, Digits.GOLD);` or `Readout.text(Zones.HERO_NAME)`, read from a body by
  `Navigate.read(Screens.HOME.gold)` or `Navigate.number(…)` while the game shows that screen. A readout marked
  `.subject()` names which one its screen shows, `Navigate.subject(Screens.HERO)`. How a fight ends is two screens
  `.after(BATTLE)`, Victory and Defeat, and `Navigate.next(Screens.BATTLE)` waits for whichever shows, so a body no
  longer waits on pictures by hand. 🗺 Screens' cut form has *read on this screen* (and *names which one it shows*)
  on a zone or digits cut; read_map lists a screen's readouts and every screen that follows it on its own.
- **Walks timed by the screens' own times**: ▶ Try and try_input write how long the screen an input opens took to
  show, `.takes(Duration.ofMillis(800))`. A walk takes the quickest path by those times rather than the one of
  fewest steps, and gives each step twice its screen's time (at least 2 s) instead of a fixed 10 s; read_map says
  each measured time. A map with no time measured walks as before.
- **Tabs and looks' shots on the map**: a tab is a screen told by its tab button picked, `Setup.named("Gear")
  .from(HERO.gearTab).tab()` with a `State.SELECTED` look on the button, so it needs no marker of its own; a walk
  presses a sibling tab directly and takes any tab as the screen it is in. Mark one from 🗺 Screens' ⋯ (*A tab of …*)
  or edit_map's `set_kind tab`. A frame showing a screen's look (Halloween) is that look's own shot, and the panel's
  *Look* picker shows the screen in it: its shot on the panel, the board and the card, and only the inputs that look
  shows.
- **Places, spots and grids on the map**: a button found only where it sits from a picture or words,
  `Button.of(Pictures.CLAIM).repeated().place(Place.rightOf(Caption.of(Texts.DAILY, Zones.QUESTS)))`, or picked so
  from a body, `Pick.at(Place.below(Pictures.EVENT_HEADER))` (`above`, `below`, `leftOf`, `rightOf`, `nearest`,
  `between`); none there presses nothing. A button with no picture of its own, `Button.beside(Pictures.AVATAR_FRAME,
  2, 0)`, is pressed at an offset from its anchor in the anchor's size, only when the anchor is found; `.grid(Grid.of(3,
  5, 1.2, 1.2))` makes it an inventory's cells, `Pick.cell(2, 3)` one of them. Both follow the anchor when the frame
  is scaled. 🗺 Screens' cut form has *A spot beside a picture, or its grid*, and the input panel a *Where* section;
  edit_map has `add_spot`, and set_input takes `side`, `anchor` and `other`.
- **Drags on the map**: a button pressed, moved and let go, `Button.of(Pictures.CARD).dragsOnto(Pictures.SLOT)` or
  `.dragsInto(Zones.SLIDER_END)` (a swipe on a phone), `.dragTime(Duration)` (400 ms else). The drop is looked for on
  the frame the button is found on; a picture drop not there leaves it unpressed, ABSENT saying so. 🗺 Screens' input
  panel has a *Drag* section (a picture or a zone, and the time); edit_map's set_input takes `dragOnto`, `dragInto`
  and `dragMs`; try_input drags as a run does.

- **Buttons on the map can be double-clicked, right-clicked, held or hovered**: `Button.of(P).gesture(Gesture.DOUBLE)`,
  `.hold(Duration.ofSeconds(2))`; a button that says nothing is still clicked. **Hotkeys take keys together or held**:
  `Hotkey.of(Combo.of(Key.CTRL, Key.S))`; `Hotkey.of(Key.Q)` reads as before. 🗺 Screens' input panel sets a button's
  *Pressed by* (and the hold's time) and a hotkey's Ctrl/Shift/Alt/Meta and hold; the cut form picks the gesture as
  the button is cut; edit_map's set_input takes `gesture` and `holdMs`; try_input and ▶ Try press the button or keys
  as a run does. An emulator takes a tap, a double tap and a long press.
- **A screen's markers are boxed on 🗺 Screens**: on its shot (board and panel) and over the live game, in a colour
  no input uses, under the inputs and not clickable, so what tells the screen shows beside what acts on it.
- **A game is checked ready before it launches**: a run waits while Steam downloads the game (a trace line each
  minute, 30 min at most) and stops with the reason when the game isn't installed or Steam is signed out, instead of
  a launch that Steam turns into a dialog nobody answers. Studio's ▶ Launch and Launch and pick wait the same,
  offer to open Steam to sign in, and offer Steam's install dialog; the Runner's game pick offers *install in
  Steam…* for a listed game this computer lacks.
- **🎮 Game lists more launchers**: Bottles programs (`bottles:`), Steam's non-Steam shortcuts, and on Windows
  the Start menu's apps and Store apps, Ubisoft Connect and Battle.net games (`url:`), and itch games. A bot lists
  and launches each like any other game (`LaunchTarget.Bottles`, `LaunchTarget.Link`).

### Removed

- **The macro recorder's leftovers**: the `@Records` marks on `Mouse`, `Keyboard`, `Wait`, `ImageClicker` and
  `ImageWaiter`, and `PictureAt`, the picture under a recorded click. Studio's ⏺ Record was already gone, and it
  wrote raw clicks at a spot.

### Fixed

- **🗺 Screens' live board lists no windows per frame**: a game window named by its class was found among every
  window twice a frame (about 9 ms each on a desktop of 12 windows). The window is now found once a second on a
  thread of its own, and a frame reads it straight. The board's line also says what drawing a frame takes,
  "N fps, M ms a read, D ms a draw", and which of the two is the limit.
- **🗺 Screens' live board reads a window through shared memory**:
  - The window's grab (shared's `grabWindow`) stays open while the same window is found.
  - It writes each frame straight into the back one of the board's two images, and the two swap on a show.
  - A frame is no longer turned into a `BufferedImage` and copied twice; ❄ Freeze copies the frame shown.
  - A game window's read drops from about 20 ms to 2–5 ms.
  - A game on a private display is read through its display agent's grab too, the frames in a file both processes
    map; before, each frame came down the agent's pipe.
- **🗺 Screens' live board reads and draws apart, up to 60 fps**:
  - The game is read on a thread of its own, paced on the clock at up to 60 frames a second.
  - The board draws on JavaFX's own pulse, only when a new frame came; no `runLater` per frame.
  - Four images in turn: the read never waits for a frame being drawn, nor writes one the render thread may still be
    uploading, and a frame not drawn in time is replaced by the next, never queued.
  - The line says both rates: "R fps read, S shown, M ms a read, D ms a draw".
- **🗺 Screens picks an input without drawing the panel again**:
  - A box clicked on a shot, or an input's line in the outline, now restyles the boxes on the panel's shot and the
    board, and swaps the picked input's part of the panel.
  - Before, each pick read every picture's cut again, rebuilt the whole panel and both shots, and matched the
    screen's pictures over its shot again. A part picked before is kept until the panel is drawn again.
  - Rows, stages and cuts are read once per read of the map and history step; cuts again when a picture is rewritten.
  - The screen's pictures are matched over its shot again only when the screen, a cut or a file changed.
  - The 1.5 s poll states the shots and pictures off the FX thread, and draws only when one was rewritten.
  - Each draw writes its time to the log, `map panel: HOME drawn in 12.3 ms (cuts …, board …, panel …)` or
    `… picked buy in …`.
- **🗺 Screens pans, zooms and drops a card without stalling**:
  - A card dropped is read back from `Screens.java` off the FX thread; the read held it 300 to 900 ms.
  - A read that only moved cards pins them on the canvas as they are; before, every card was built again.
  - Scrolling no longer asks whether the tree should turn: only a resize does.
  - The canvas's own changes (grid, link paths, scaling while moving) are in the toolkit's changelog.
- **🗺 Screens shows the work, not a tree, laid out by ELK** (`plugin.map.ElkLayout`):
  - The map is laid out by ELK's layered algorithm, in ranks from the first screen, by every way between screens,
    not by the entrances alone. The entrances weigh most, so they set the ranks, and each rank is ordered to cross
    fewer ways.
  - Every way is routed by ELK too, square and clear of the cards. A way back runs back against the entrances
    instead of wrapping around the whole map, and two ways between the same screens each have their own path.
  - A card moved by hand keeps its ways routed by the canvas, as before. So do the ways to and from popups.
  - Popups, and screens no way reaches, are packed beside the rest.
  - The map still turns to fit the window, folds the screens a screen's entrances open, and keeps cards moved by
    hand. Should ELK fail on a map, the toolkit's layered layout places it instead.
  - A layout costs 55 to 75 ms both ways on a map of 45 screens and 160 ways, so the same cards and ways are not
    laid out again on a redraw, and ELK is warmed off the FX thread as the window opens.
  - **The SDK depends on ELK 0.12.0 at `compile`**, with EMF, Xbase's runtime library and Guava (pinned
    33.7.2-jre). Every bot carries about 8.5 MB more: the user's call (2026-10-22).
- **🗺 Screens' links in focus** (`ScreenMap`, the toolkit's `GraphCanvas.setFocusLinks`):
  - At rest the entrances are drawn full, with their chips; the other ways are faint, without theirs.
  - The screen under the pointer, or else the screen picked (a click, the outline, a search hit), lights every way
    in and out of it, chips included, over the rest, which go faint, entrances too.
  - **⇄ All links** in the toolbar draws every way in full, as before; this computer remembers it, off at first.
- **The assistant's guide says Discovery is breadth first**: it still said to finish each opened screen before the
  next input (the order before 2026-10-16). The guide, crop_pictures' fields and try_input's description are
  shorter, 43 484 → 40 752 characters, leaving room under `SdkToolBudgetTest`'s 43 500.
- **A game a place can't start is greyed, with why** (`SessionBootstrap.placeRefusal`): the Runner's game choice
  greys the games the bot's "Run the game in" can't start ("can't run in the game VM" for Lutris on Windows), and
  Launch and pick greys each place by the game, with the reason as its tooltip. It reads the system, the installed
  programs and the VM's launch rules, never a launcher open now; `docs/display-pipeline.md` §2 has the matrix.
- **An emulator source looks its instance up once per two seconds**: `EmulatorSource` asks a scan at most 2 s old
  (`Platforms.recent`) instead of running every product's tools on each capture while the emulator boots, and
  asks afresh before it launches one.
- "Project default" and "Whole desktop" are named once (`CaptureLabels`), and `CaptureSource`'s javadoc names its
  fourth surface, an emulator or phone.
- **The game dialog opens on the last list it found**: `GameCatalog.scan` saves what it lists to
  `<cache>/games.json`, and the dialog shows it at once, then scans in the background. Only a game added, removed or
  renamed changes the grid; every other tile stays as it was. The Runner's "not installed" reads the saved list
  until a scan answers. A file of another version, or one that doesn't read, counts as none.
- **"Close it and launch" closes the launcher in the way**: for a Lutris game on the Steam runner that is Steam.

### Changed

- **A launcher open on the desktop is closed on request, and a run never falls back to it.** ▶ Launch, Launch and
  pick and the assistant's private launch ask "Steam is open on your desktop: close it and launch?" and close it.
  A bot run whose settings say a private display stops with the reason when the launcher is open, the display
  doesn't come up or the game opens no window there, instead of starting the game on the desktop.
- **A plugged-in phone shows up.** 🎯 Capture Source, 🎮 Game and the emulator picker start the adb server as they
  open, then list again: with no server running, a phone on a cable was simply missing. Capture Source has a
  Phones section, each phone saying where it stands ("Allow USB debugging on the phone", offline, not connected)
  with ＋ Connect a phone…; 🎮 Game lists a phone whose apps haven't been read yet, with what it waits on.
- **The bot's games and the runner's pick are two parameters.** `Sdk.launchTargets` is the games the bot's author
  supports, shown in the Parameters window only; the new `Sdk.launchTarget` (`LaunchChoice`, `SdkValue.Id.LAUNCH_TARGET`)
  is the one the person running the bot picks in the Runner, among the author's games this computer's system can
  start, a game this computer lacks greyed "(not installed)". A run starts the pick, else the first available. A bot
  without `launchTarget` has it written when Studio binds the SDK.
- **🎮 Game no longer grows the list.** A pick goes first in `launchTargets` and is held once, however it was
  spelled; the dialog shows the bot's games as pills, each with a ✕ to remove it. Every tile carries its launcher's
  badge, and the header, the pills and the Runner say what launches it (`Hades II · Steam game 1145350`).
- **Capture follows an emulator or phone app.** Picking an `emu-app:` game, in 🎮 Game, an emulator block or the
  Runner, also points `Sdk.captureSource` at its device. Any other game's window is picked once it is up.
- **🎯 Capture Source ▸ ▶ Launch and pick…** starts the game this computer launches, on this desktop, in a private
  display or in the game VM, lists the windows it opens and recommends the game's: new, not the launcher's own
  (Steam, Heroic), the biggest. A pick saves the window by its class, and its title only when the class is generic.
- **A phone is saved by its serial.** Pickers write `CaptureSource.emulator("R58M…")` and `emu-app:<pkg>@R58M…` for
  a phone instead of its model name, which the adb server reports only once USB debugging is allowed. A bot that
  saved the name still finds the phone; an emulator is still saved by its name.

- **`SdkValues` fields are typed by shape**: `ManagedMethod<Run> RUN`, `ManagedParam<Flow> FLOW`,
  `ManagedOpenSet.EnumGroups<Outcome> ACTIVITIES`, `ManagedClasses<Screen> SCREEN_MAP` and so on, for contract
  0.11.0's sealed `ManagedValue`. `ACTIVITIES` is declared with `ofEnumGroups`. A bot sees no change.
- **The vision results are declared by their methods.** `Vision.lastMatch()`, `Matches.none()`,
  `Vision.lastColorMatch()` and `Text.lastMatch()` carry `@Fills`, and the host draws the pill; `SdkTypes`'
  `MATCH_RESULT`, `MATCHES`, `COLOR_MATCH`, `TEXT_MATCH` and `ResultEditors` are gone. A bot sees no change.
- **Declarations trimmed**: `OcrOptions.defaults()` and its nine withers are one call (`SdkTypes.OCR_CHAIN`); the
  geometry editors ask the host for their declaration (`GeometryEditors::point`); `SdkRunOverlay.PART`. The
  precision chains stay one per wither: a chain on a constant (`Precision.TIGHT.minArea(400)`) does not end at a
  factory call, which a wither chain needs.

### Added

- **The start screen, and screens that follow on their own.** `Setup.start()` marks the screen the game opens on,
  its loading screen: it has no way in, and the map's root is it. `.after(LOADING)` (`Way.onItsOwn`) is a way in
  with no input: Home shows by itself once loading is done, and so does the screen after a transition (Battle
  `.after(ENTERING_BATTLE)`, Entering battle opened by Map's Fight). A walk presses nothing on such a way: it waits
  for the next screen, up to the screen it follows' `.loads(Duration)` (60 s by default), and a screen still
  shown then ends it stuck: "Stuck loading on Loading: Home did not show in 60 s", server or connection trouble. A
  transition the game shows too briefly to see is passed, and a game just opened, showing nothing of the map yet,
  is waited for as long as its start screen loads.
  - **🗺 Screens**: New screen… offers "None: the game opens on it"; ⋯ Screen has Start screen and The next screen
    shows within…; Ways in has ＋ After a screen, on its own…. The card says "start screen", the outline puts a
    screen that follows another on its own next to it, and read_map says who follows whom and in how long.
  - **edit_map**: `set_kind` `start` (a new start screen when none is called so), and `add_way` with no input, given
    `seconds`. `remove_way` from that screen with no input takes it off.
- **Panels.** `Setup.named("Upgrade").panelOf(HOME).from(HOME.upgrade)` says, in the code, that Upgrade is shown
  inside Home: a screen of its own, walked as any screen Home opens, and found over Home while Home's markers still
  show, however it is opened. Its class stays beside Home's in `Screens` (`HomeUpgrade`, `Screens.HOME_UPGRADE`).
  ⋯ Screen ▸ A panel of Home marks it; its card, the outline and read_map say "panel of Home".
- **🗺 Screens' outline folds, and lists the screens shot last.** ⊟ Collapse all and ⊞ Expand all shut or open every
  line; Inputs that open a screen folds away each input tried that opened nothing (All inputs shows them again).
  Recent, at the top, lists the 10 screens whose shot was taken last, the newest first, and moves as a shot is
  retaken.
- **🗺 Screens makes a strip or a tree as an input.** ＋ Strip… and ＋ Tree…, beside ＋ Hotkey…, tick the screen's
  buttons in no strip or tree, in order, and say how it scrolls (the wheel by some notches, or a drag; a tree may
  also fit on the screen). In the cut form, every cut marked a new strip makes one strip, in order, and every cut
  marked a new tree one tree (before, each made its own); with several cuts, *Buttons → one new strip* and
  *Buttons → one new tree* mark them all at once.

### Changed

- **The plugin's types and managed values are named by their classes**: `.types(SdkTypes.class, FlowTypes.class,
  ScreenTypes.class, CaptureTypes.class, SettingsTypes.class)` and `.values(SdkValues.class)`. `SdkTypes.ALL`,
  `SdkTypes.PARTS`, `SdkValues.ALL` and each part holder's `ALL` are gone; a new type, shape or value is its
  field. The type menu keeps its order; `managedValues()` now lists `CAPTURE` where it is declared, after
  `LAUNCH_TARGETS`. Needs the contract's next release.
- **🗺 Screens' live feed and the `Screens.java` tab no longer freeze Studio.** The map is read once and kept until
  the bot's code changes (a history step, a write, `Screens.java` changed on disk): a map of fifty screens took
  300–900 ms on the FX thread, and the feed read it every second, each card at each draw.
- **edit_map's `popup` and `start` are one action, `set_kind`**, `as` `screen`, `popup`, `start` or `panel`.
  `screen` takes whichever mark the screen had off.
- **🗺 Screens goes full screen, and its live game runs at about 30 frames a second.** ☰ Outline and ▤ Panel hide
  either side, and this computer remembers which; ⛶ or F11 makes the window full screen (Esc leaves it). ● Live
  reads the game every 33 ms, not 125, and draws each frame into the same image; the line under the board says how
  many frames a second it draws and what a read of the game takes, "the capture is the limit" when a read takes
  longer than a frame. ❄ Freeze still keeps the frame lossless.
- **🗺 Screens' cuts close, move and say why.**
  - **A free shape** closes on a click on its first corner (drawn as a ring), on ✓ Close shape, a double-click or
    Enter. The line under the board says how.
  - **A drawn cut** is picked by a click (on its number, for a free shape): a drag moves it, its corners resize a
    box or an oval, and Delete or ✕ Take it off removes it.
  - **A save says what it answered** on the board itself, red when refused. A refused cut stays drawn to fix and
    save again, and the cuts that saved are dropped.
  - **The cut form and New screen** open again with the reason at the top instead of closing silently.
- **🗺 Screens' ❄ Freeze names a new screen first.** A frame that shows no screen of the map offers New screen…
  first; once it is written, the frame is that screen's and cutting starts on it, its marker first, so the cut form
  offers it. New screen from here… on a known screen does the same.

### Fixed

- **🎮 Game shows the game just picked.** The dialog remembered the pick before writing it, so the toolbar
  relabelled from the old first launcher; it remembers after the write now, and a refused pick is not remembered.

## [1.5.0] — 2026-10-18

### Added

- **🗺 Screens edits a tree by hand.** A button's Tree… makes it a node of one of the screen's trees, or of a new
  one dragged, wheeled or fitting on the screen; one in a tree says which node it is and can come out. A tree picked
  on the board draws its nodes where their offsets place them: a node dragged beside one it is linked to is placed
  there, in that node's size, and a click picks its button. Each node is moved, taken off, given what unlocks it
  (Unlocked by…) and where it sits from a node (Place…); ＋ Node… adds one more of the screen's buttons, and Scroll
  sets how the tree scrolls. Its ▶ Scroll and measure measures the linked pairs in view, moves the view once toward
  its end or its start, and measures again, as try_input does over a node. ▶ on a tree's row measures it the same
  way instead of clicking its first node.
- **🗺 Screens edits a strip by hand.** A button's Strip… puts it last in one of the screen's strips, or in a new one
  turning the wheel; one in a strip says where and can come out. A strip picked on the board lists its buttons in
  order, each moved or taken off, ＋ Member… one more of the screen's buttons, and sets how it scrolls: the wheel's
  notches, a drag toward a side, or none, which takes the strip off once you say so. Its ▶ Scroll and measure scrolls
  it once as try_input does, over a button that shows, and writes how far it moves and how long it glides.
- **🗺 Screens edits a button or a hotkey by hand.** The input picked on the board shows its editors under its row:
  its result, information only, comes and goes, never (with why) and locked (with the picture proving it); a button's
  looks, each with what it means, reordered or taken off, one more from a picture, and whether it cycles through them;
  whether the screen shows it more than once, and the copy each way it opens goes through; a hotkey's key. Its ▶ Try
  takes try_input's own settings: which copy, the name of the screen it opens, how long it is given, and whether the
  game stays. ＋ Hotkey… adds a key the screen answers.
- **🗺 Screens cuts on the frozen frame.** ✂ Cut on a frozen frame (or a screen's shot) draws pictures on the board
  itself, no window over the game: a box, an oval or a free shape, several at once, with ▨ a part a run skips. A form
  then asks what each is — the screen's marker, one more, a picture it never shows, a button (shown at times, while a
  method holds), its way back, another look of a button, a look of the screen, a button of a strip or a node of a
  tree, an area (Zones), the digits of a number, or a new image for a picture — with its screen and tags, and saves
  it by crop_pictures', save_region's, save_digits' and edit_pictures' own code, the frame's pixels as they are. The
  panel's ✂ buttons cut there; their ▾ cuts over the game window as before.
- **🗺 Screens drives the game live.** ● Live on the Screen tab draws the game about 8 times a second, as the
  assistant's look tools read it (the private display, the emulator, else the watched window); a click, a drag, the
  wheel or a key on it goes to the game through the click, key and scroll tools' own input. The line under the bar
  names the screen the game shows, by its markers, lit on the graph and in the outline, with its inputs boxed; a
  click on one of its inputs that opens another screen mapped already offers *Record: A · input → B*. ❄ Freeze keeps
  the frame, lossless: *Retake its shot*, or *New screen* with the frame as its shot, under the screen last
  recognised and opened by the input last clicked there. *Missed frames* opens a frame a run saved the same way, and
  ▶ Launch starts the game from the board.
- **🗺 Screens has an outline.** The map as a text tree sits left of the graph: each screen with its inputs under
  it, and under an input the screen it opens; popups and screens not reached are grouped below. A filter keeps
  the screens and inputs whose words match, and *Owes* / *Untried* keep only what is left to do. Picking a line
  picks the screen on the graph, and a right-click gives the screen's or the input's ⋯ menu.
- **🗺 Screens shows a screen big.** The centre is now *Graph | Screen*: a line picked in the outline shows its
  screen's shot as big as the tab, each input boxed; a box clicked picks its input, which the panel shows first
  with the screens it leads to. The wheel zooms, *Fit* fits it again. A card's right-click *🔍 Show it on the Screen tab* opens the tab.
- **A way into a screen mapped already, by hand.** An input's ⋯ ▸ Result ▸ *Leads to a screen on the map…* (and
  the picked input's *Leads to…*) records what try_input records for an input that led to one mapped already;
  edit_map's `add_way` does the same for the assistant.
- **The panel edits all of a screen.** *Ways in* lists each way, its ⋯ setting when it is open or taking it off;
  *Looks* sets the method each look shows only while; *Way back* ✕ takes its own way back off; *＋ Marker from a
  picture…* adds a marker, or a picture the screen never shows, from the pictures the bot has.
- **A tree of nodes is an input.** A research or skill tree is a `Tree` field of its screen:
  `Tree.of(List.of(Node.of(Pictures.DAMAGE), Node.of(Pictures.HEALTH).after(List.of(Pictures.DAMAGE))
  .beside(List.of(Beside.of(Pictures.DAMAGE, 1.2, -0.6))))).dragged()`. Each node is one of the screen's buttons.
  `after` says which nodes unlock it. `beside` says where it sits from a connected node, in that node's widths and
  heights, so no pixel or resolution is written down. The tree says only how it scrolls: `.dragged()`,
  `.wheel(notches)`, or neither when it fits on the screen.
- **`Navigate.press` reaches a node of a tree anywhere on it.** It finds the nodes in view, follows the offsets from
  one of them to the node, and drags or scrolls the view there. Each move is at most 80 % of the frame, and the next
  look plans again, so an overshoot is corrected. When the node is not reached, the press is `ABSENT` and says why:
  no node in view, no chain of offsets, the view stopped moving, or the node is not where its offsets put it.
- **Discovery maps a tree.** `edit_map group` (kind `tree`, by `drag`, `wheel` or `none`) makes the screen's buttons
  a tree, and `edit_map link` records which nodes unlock a node. `try_input` with `scroll` over a node (or the tree's
  field) measures every linked pair in view, moves the view once, and measures the pairs the move split; it writes
  each offset. `read_map` lists a tree's nodes by their lines, with their offsets and looks, and names the nodes no
  offset places. `crop_pictures` takes `state: locked`, `done` or `busy` for a node's look.
- **🗺 Screens draws a tree.** A tree's row has a 🌳 button that draws its nodes in the picture window, each where
  its offsets from the first node place it, with a line for each unlock. Nodes no offset places yet sit in a row
  below. Clicking a node shows its picture, or the screen it opens. `read_guide` tells Discovery how to map a tree.
- **A button's look can say locked, finished or busy.** `State` gains `LOCKED`, `DONE` and `BUSY`. A button showing
  one is never pressed, as a disabled one is. `Navigate.press` reports `Pressed.Result.LOCKED`, `FINISHED` or `BUSY`,
  and `Pick.untilNone()` stops on it.
- **The assistant asks itself why when it gets stuck.** Every stage of `read_guide` ends with what to do when a
  tool refuses, or a run goes wrong, twice for one goal. The assistant stops and says what the refusal means, what
  the tool assumes and whether the guide already answers it, then changes its approach. Discovery also says what a
  marker is (a title or an icon only its screen shows, never a close button) and that a view doing another job is a
  screen of its own.
- **🗺 Screens finds a screen by more than its name.** *Find a screen…* lists the screens whose name, constant,
  input fields, pictures or notes hold the words. Each row shows the marker and the name, and what matched when it
  was not the name (`input beerBuy`). ↑ ↓ and Enter, or a click, zoom the map to that screen at a readable size.
  Esc fits the map again. The overlay editor's map has the same field.

- **`Navigate.press`: a body presses the map's inputs.** `Navigate.press(Screens.MARKET.beerBuy, Pick.untilNone())`
  walks to the input's screen when the game is elsewhere, scrolls its strip to it, clicks the copy the `Pick` names,
  closes popups and waits where the map says it leads. It returns `Pressed`: `result()` is `DONE`, `DISABLED`,
  `ABSENT`, `NOT_NOW` (the way there or the input is not open now, locked or never done) or `LEFT` (it led to a screen
  the map does not say), `landed()` the screen after and `times()` the presses. `press(Hotkey)` too.
  - `Pick.untilNone()` presses again while the game stays on the screen, until the button is gone or shows its
    disabled look, at most 50 times: Buy until the money runs out. A disabled button is never pressed.
  - `Button.cycling(List.of(X1, X10, X50))` is one button that shows its next look on each press, the first again
    after the last. `Pick.until(Pictures.SPEED_X50)` presses it until it shows that look, at most once round; already
    showing it is no press. Beside a cycling button, the `Pick` editor offers its looks.
  - A button not in view yet is waited for a step's time (10 s) before its first press, so a press follows the one
    that brings it up: Play, then a card, with no wait between them. A strip's member is scrolled to instead.
  - `Navigate.state(button)` is how a button looks now (`State.DISABLED` for a greyed Buy), nothing walked or scrolled.
  - A button whose looks all match is the look that matches best: a green Play also passed for its grey look, and
    was read as disabled. Each copy of a repeated button is the look that matches it best too.
  - `Pick.untilNone()` on a repeated button presses the first copy not greyed out: a Claim under grey ones is pressed,
    and the button looks disabled only when every copy does.
  - A popup a press brings up (each Claim's rewards) is closed and `Pick.untilNone()` goes on pressing.
  - A walk's step that did not reach its screen is done once more before another way is planned: a click lost to lag,
    or one the game took to pan its view.
  - In a block, an input is picked from the map: a screen, then one of its fields on its shot, each boxed where its
    picture was cut, or from the list beside it. Only what the slot takes is offered: a button slot shows the buttons,
    a strip's members under it, no hotkey. The pick is written `Screens.MARKET.beerBuy`.
  - A `Pick` has its editor (First, Nth, Each, Until none, and the order) and shows only beside a repeated button; an
    `Order` is a pad of arrows, the old direction pad.
  - The assistant's guide writes bodies on `Navigate.press`, never picture chains.

- **The map tools name an input by its field.** `edit_map` and `try_input` take `picture: beerBuy`, the field
  `read_map` lists, as well as the picture; a strip's field tries its first member by its notches. `edit_map`'s
  `set_input` sets `repeated`, a button the screen shows more than once. `read_map`, the 🗺 window's rows and the
  constant view say a button's copies (`repeated`) and a strip's scroll as measured (`wheel -5, step 120px, settles in
  400 ms`, or `not measured`).

- **Lists that scroll, named by their buttons.** `GameScreen.lists(List.of(ScreenList.of(-5, List.of(
  Pictures.TAVERN_HOME, Pictures.ARENA_HOME, …))))` says some of a screen's buttons sit in one list or column. No
  number places it: a member is looked for anywhere along the band its members were cut in, so a Home column whose
  icons shift as others come and go still finds it.
  - A member out of view is scrolled to with the wheel over a member that shows, up to `ScreenList.SCROLLS` (8)
    times each way. A scroll after which no member moved met the list's end, and the scroll turns back once, so a
    run finds the list scrolled anywhere. Where the members are says it, not the pixels: a list over a moving fight
    is no longer taken for moving.
  - After each scroll the list is looked at until it holds still (up to 3 s): one that glides on, or starts late,
    is judged once it stops. With no member showing (an end of icons the list does not name), the wheel turns over
    the middle of the band, and three such scrolls the first way turn it back. Firestone's Home column is reached
    from either end.
  - The assistant's edit_map `in_list` takes the list's `members` and `notches`; `read_map` and 🗺 Screens count
    anywhere along the list as a member's place, and one scrolled out of the shot is only a note.
  - 🗺 Screens draws a list whole on a screen's shot: a strip over where the list sits with every member's picture,
    in the list's order, the wheel scrolling it. A member that comes and goes is faint. A click picks the member's
    input.
- **A button a screen shows more than once.** Copies of one picture may open different screens, so each copy is an
  input of its own: `Input.click(Pictures.MISSION_GO).nth(2)` is the second copy in reading order (top to bottom,
  then left to right), with its own result in the map. `Input.click(Pictures.CLAIM).each()` is a chore done on every
  copy in turn, the game let settle between them; a greyed-out copy is skipped.
  - The assistant's `try_input` takes `match` (from 1) and records the copy it clicked. Copies are counted as a run
    counts them (any of the button's looks, along its list). The input `crop_pictures` cut once for the picture
    becomes one untried input per copy shown, so Discovery tries every one.
  - An `each` input presses the copies last to first, so a card claimed and gone shifts none still to press.
  - `which_screen` with `everywhere` numbers each copy of a picture it finds more than once, as `match` counts them.
- **Discovery goes breadth first.** A screen an input opens gets its marker and its inputs cut at once; then the
  screen it came from is tried on, and the new one waits until the screens above it are finished: main screens
  before the panels under them. Help, rules and leaderboards (kind info, or a picture named so) are tried last on
  their screen, and the screens they open are explored after every other.
  - `try_input` no longer refuses while a screen opened from this one is unfinished; it still refuses while a
    screen owes its marker. A screen finished walks to the next screen to explore, the shallowest with inputs
    left, and `read_guide` names it.
- **🗺 Screens opens at once.** The cards' shots load after the window shows. Firestone's 36 shots took 1.7 s to read
  before the first paint, and now cost the window under 10 ms. Reading the map every 1.5 s happens off the window's
  thread too.
- **Round and free-shape pictures.** A picture can be cut as an oval or as a polygon you click corner by corner;
  what lies outside it is transparent, and a run skips it, so a round button or an odd-shaped icon matches over any
  background.
  - ✂ Capture Templates' toolbar, and so 🗺 Screens' ✂ Cut, has a third shape, ✎: click each corner; a
    double-click or Enter closes the shape, Backspace removes the last corner, Esc drops the shape.
  - The assistant's `crop_pictures` box and `edit_pictures`' replace take `shape` (`rect`, `ellipse` or `polygon`)
    and a polygon's `points`, whose box is the one around them. The picture each reply shows has its left-out part
    checkered, so an icon the shape clipped is seen.

- **The assistant's tools take real types**, so a wrong value is refused before the tool runs, naming the right
  ones:
  - `crop_pictures` cuts one picture or many: each box is an object (`name`, `x`, `y`, `width`, `height`, an
    `ignore` part, and `marker`, `back`, `sometimes`, `popup`, `variantOf` with `state`, `when`, `screenLook`), in
    place of `"name x y w h"` lines. `crop_picture` is gone; one picture is a list of one.
  - `try_input` tries one input or several: `inputs` is a list, each a picture (with `scroll`) or a key and its
    `opens`, `never`, `locked` and `kind`. Several stop at the first that leaves the screen, as `try_inputs` did;
    `try_inputs` is gone.
  - `edit_map` takes one action and only that action's fields; `did` and `kind` are choices.
  - `kind`, a look's `state` and `write_notes`' `reached` are choices too.

- **Fewer assistant tools, each taking an action**: 37 where there were 63, about 10% fewer characters for a client
  that loads every schema on every request.
  - `edit_flow` makes every flow change: `add_activity`, `set_activity`, `rename_activity`, `remove_activity`,
    `connect`, `disconnect`, `set_start`, `add_subflow`, `add_flow`, `rename_flow`, `remove_flow` and
    `set_flow_method`, each once its own tool. `read_flow` stays.
  - `edit_pictures` renames, deletes, re-cuts (`replace`, its `ignore` part an object as `crop_pictures`') and tags
    pictures (`tag`, `untag`, `set_tags`); `edit_tags` declares, renames and deletes a custom tag.
  - `setup` reads where the bot looks, what it launches and its settings in one answer, and sets each
    (`set_capture_source`, `set_setting`, `use_emulator`, `set_launch_target`).
  - A reply says how long its call took only when that was 3 s or more; `tool-times.tsv` still keeps every call.

- **edit_map: the assistant fixes the map by hand**, as 🗺 Screens' menus do and by the same code, clicking
  nothing. One tool, an action per edit: `rename`, `delete`, `popup`, `set_input` (its result, kind, never, lock,
  coming and going), `reset_input`, `remove_input`, `use_as_back`, `remove_back`, `remove_way`, `way_when`,
  `input_when`, `look_when` and `new_screen`. An input is named as try_input names it (picture, scroll, key). The
  guide and the Discovery and Upkeep steps say to fix a wrong record with it rather than by trying the input again.
  - `remove_back` takes a screen's own way back off and makes it an untried input again: a panel taken for the
    screen's way back.
  - `remove_way` takes a way in off; when it was the tree's, the next way in becomes the tree's. A screen's only way
    in stays: delete the screen instead.
  - `look_when` sets when one of a screen's looks shows.
  - A way's "open only while" set on a way the screen does not have now says so, instead of reporting it written.
  - A new screen opened by an input of one of its parent's looks no longer copies that input onto the parent.
  - An edit that left the map as it was (a name taken, no such way) is a refusal, not a success.
  - Use as the way back keeps the way back it replaces as an untried input, and a rename refuses a name another
    screen has (in the window too).
  - A condition ("open only while", "there only while", a look's, crop_picture's `when`) must be a method
    reference such as `Firestone::eventOn`: it is written into `Screens.java` as given, so other text is refused.
- **🗺 Screens fills the window and answers clicks.** The tree lays out rightward or downward, whichever the window
  shows bigger, and picks again on resize. The toolbar has − Fit +. A click on a link shows the input that takes
  it; a right-click on a card or a link opens its menu. A link's menu sets "Open only while" to one of the bot's
  boolean methods, a new one, or Always, and an input's row does the same for when it is there. The link shows
  the method. A click on a screen's shot opens it big, its inputs boxed, the wheel zooming. The picture window
  reopens after it is closed.
- **🗺 Screens' picture window goes back, zooms, and the map has a guide.** A picture opened from a screen (its
  row, a box on its shot, a link) has "← <screen>", which shows that screen's shot again in the same window. A
  picture zooms with the wheel in whole-pixel steps, never blurred, and a drag moves it. The toolbar's **?** opens a
  legend of the map's signs: the toolbar, a card's ring, pills and badges, solid and dashed arrows, the panel's
  buttons and an input's ⋯ menu.
- **try_input walks to the screen first** when the game is elsewhere, and refuses an `opens` whose marker does not
  show on what the input opened: nothing is written.

- **A button's looks, a screen's looks, and conditions on the map.** A button that changes its look stays one
  input: `Input.variants(List.of(Variant.of(Pictures.SHOP_BADGE, State.BADGE)))`. Any look finds it, and a
  `State.DISABLED` look is never pressed. `Way.whenLooks(State)` takes a way only while the button looks so. A
  screen dressed otherwise (an event's theme) is one of its looks, not a screen of its own:
  `GameScreen.variants(List.of(ScreenVariant.named("Halloween").marker(…).inputs(…)))`. A look has its own marker
  and the inputs only it has. `Input.when`, `Way.when` and `ScreenVariant.when` take a method of the bot or of a
  plugin, `Firestone::eventOn`. A run asks the method before walking that way. Studio's tools hold only its name,
  so they read it as unknown, which never closes a way. An expression goes in a bot method of its own.
  crop_picture takes `variantOf` + `state`, `when` and `screenLook`, and which_screen names the screen's look
  that shows. read_map, 🗺 Screens' panel and a `Screens` constant's view show each button's looks with a ◀ look ▶
  toggle and where each look leads. Deleting a picture that only `Screens` uses takes it out of the screen instead
  of refusing.

- **🗺 Navigate in the palette.** `Navigate.to`, `isOn` and `where` are blocks under Interaction. A block's screen
  is picked from the bot's map: a button showing the screen's marker and name lists the map's screens (popups only for
  `isOn`), and the pick is written as the `Screens` constant. A block dropped before a pick holds `null`, which `Navigate`
  reads as no screen. The assistant's Setup stage says the home method can be `Navigate.to(Screens.HOME)` once
  Home is mapped.
- **The game's screen map as Java (`api.screens`).** A bot's `Screens` class holds one `GameScreen` constant per
  screen: its marker picture, the way in it was found by (`from(Way.of(HOME, Input.click(…)))`), other ways in
  (`alsoFrom`), its way back, and its inputs (`Input.click`, `key`, `scroll`). Each input says what it did
  (`Did.IN_PLACE`, `NONE`), its `Kind`, or why it is never done; `sometimes()` marks one that comes and goes,
  `locked(picture)` one proved locked, and `popup()` a screen outside the tree. It is the managed value
  `SCREEN_MAP`; a screen named inside another is held by its constant, like a sub-flow.
- **`Navigate.to(Screens.X)`** walks the map at run time. It finds which screen the game shows by its marker, does
  each input on the shortest way, and waits up to 10 s for each next marker. A popup that shows is closed first,
  and a step that lands elsewhere is planned again from there. It answers false when the way passes an input that
  comes and goes and is not showing, or a locked one, and for a popup, which shows on its own. It throws
  `BotStuckException` when the game is on no screen of the map, steps keep landing elsewhere, or a picture on the
  map's way is gone. `Navigate.isOn` and `Navigate.where` say where the game is. `runFlow` and
  `trial` read the bot's `Screens` class. Not in the palette yet.
- **🗺 Screens draws the map.** A new toolbar button, and a Screens tab in the overlay editor, show the bot's
  `Screens` as a tree from the first screen, left to right. Each card shows the screen's marker, its state
  (owes its marker in red, inputs untried in amber, finished in green), how many of its inputs were tried, its
  shape, its stage from the notes, and badges for chores and locks. The input each screen was found by is drawn
  on its arrow. Other ways in and ways back are dashed and can be hidden. A screen that shows only at times or is
  locked is drawn dashed. A double-click folds a screen's subtree. The window has search, a minimap, Fit, and
  PNG export. Its side panel lists the selected screen's inputs and what each did, with what the notes say of it.
  From there you can ▶ Try an input, ✂ Cut its marker or more inputs, and 🧭 Go here, by the assistant's own
  try_input and go_to_screen. The map redraws while the assistant adds screens, and the screen being tried
  pulses. During a run the screen `Navigate` reached is lit, with a trail of the screens before it.
- **The run bar names the screen the bot is on**: `Collect · 🗺 Campaign · clicked · line 42`.
- **🖼 Manage Pictures groups pictures by screen.** Under a *Screens* heading, each screen of the map is a
  read-only group of the pictures its marker, inputs and way back name. Nothing is stored: a picture on two
  screens is under both, and a renamed picture follows its constant. Deleting a picture `Screens` names warns
  the same way as one the bot's code uses.
- **The assistant's Discovery writes `Screens`, not GAME.md.** crop_picture with a screen adds an untried input
  to that screen's constant; with `marker` it sets the marker, and on a bot with no map it starts the map's first
  screen; `back` sets the screen's way back, `sometimes` marks an input that comes and goes, and `popup` with a
  marker adds a popup. try_input records what each input did on its `Input`: an input that opens a screen adds the
  screen below the others, reached from this one and owing its marker. One that leads to a screen already mapped
  becomes a way into it, or this screen's way back. When the map cannot name that screen from here, the input
  says `Did.LEAVES`. try_input also takes `locked` (the lock's picture) and `kind`. The order of Discovery comes
  from the graph, breadth first (see "Discovery goes breadth first" above). A marker still
  owed holds every other screen back, unless the screen's notes say why with `Owed: marker — <why>`.
- **go_to_screen** walks the game to a screen of the map, as `Navigate.to` does at run time. **which_screen** first
  says which screen of the map the game shows, by the markers, nearest the last one seen first.
- **read_guide reads where the bot stands from `Screens` and the notes.** Discovery stays open while the map has
  no screen, or owes a marker or an untried input, or the notes owe something. Each screen's stage is still the
  `Stage:` line of its section in GAME.md. GAME.md now keeps prose only: what a screen spends and earns, its
  timers, badges and quirks. Its old Map, Entrance, Marker, Untried, `- tried` and Shape lines are no longer read;
  a game mapped that way is discovered again.
- **`Rect.translate(dx, dy)`**: the same region moved, its size kept. A match found in a part of the screen
  goes back to the whole screen with the part's top-left.
- **`Key.named(String)`** reads a key a person typed: as the enum names it (`PAGE_UP`, `page up`), as printed on
  the cap (`Esc`, `[`), or a digit (the top row's). Hidden from the palette; the assistant's key and try_input
  use it.
- **A picture file is decoded once.** Its pixels are kept while the file is unchanged on disk (same modified
  time and size), so a run that opens the same picture again, and the assistant's look that builds every
  picture anew on each call, copy memory instead of reading and decoding the PNG. At most 64 MB is kept.
- **A group's pictures are matched side by side.** `whileFind`, `ifFind` and the other group checks, their
  compare forms, and `clickBest` read one capture and match every picture of the group on it in parallel. The
  frame is prepared once, and `clickBest` captures once where it captured once a picture. The assistant's
  which_screen and the "Screen:" list of describe, click, key and try_input do the same for every picture.
- **The assistant's "Screen:" list looks for each picture where it was cut.** A picture whose constant says where
  it was cut (`.at(Rect)`) is looked for within 48 pixels of that place, scaled to the frame, so the list after
  describe, click, key, scroll and try_input costs a fraction of a whole-frame search (2.1 s instead of 17 s
  for 190 pictures). A picture away from its place is not listed there; which_screen and find_picture still look
  everywhere, and so does a bot's run. The list and which_screen scale each picture from the frame it was cut
  from (`.in(Size)`).
- **Every assistant tool says how long it took.** Its reply ends with one line, the total and where the time
  went, longest first: `Took 18.6 s: matching 9.2, reading text 5.0, settling 4.1.` The parts are capturing,
  watching motion (the screen read before acting), settling (the game given time to answer), matching pictures,
  reading text and waiting (wait_for_picture's pauses); a part under 0.05 s is not named.
- **Manage Pictures sorts and filters.** The gallery sorts by name (A–Z, Z–A), by when a picture was cut
  (newest, oldest) or by size; shows only the pictures the bot does not use, or only duplicates and near twins
  (a recut a few pixels off counts), each tile naming its twins; and Ctrl-click on a second tag shows the
  pictures under either, or with *Every tag* under both. The sort, the filter and *Every tag* are remembered for
  the next window, and an open gallery redraws as soon as a picture or a tag changes on disk (the assistant
  cutting one, say), without being reopened.
- **Each screen the assistant explores is a picture tag.** A picture cut with `screen` carries that screen's
  tag, declared on its first cut (`try_input` declares it as the screen opens), so Manage Pictures groups the
  pictures screen by screen.
- **The assistant explores a game one screen across at a time.** `crop_picture` takes `screen` and `marker`:
  a marker is noted in that screen's section, and every other cut is an untried input. `try_input` clicks one (or
  taps a hotkey) and records what it did: opened a screen (its Map line and a section owing a marker), changed
  this one in place, or nothing; an input that spends premium currency is recorded `never`, not clicked. A screen
  whose inputs all open screens is a menu, any other an activity. It explores each screen across, then down: it
  refuses while a screen owes its marker, while a screen this one was reached from has an input left to try, and
  while another branch begun is not finished. `Owed:` lines and untried inputs keep `read_guide` in Discovery and
  are listed there.
- **Several pictures in one call.** The assistant's `crop_pictures` cuts many boxes of one screenshot, a line
  each (`name x y width height`, optionally `ignore x y width height`), with one `screen`, `tags` and `marker`.
- **A picture can leave a part out.** The assistant's `crop_picture` takes a box to ignore (`ignoreX`, `ignoreY`,
  `ignoreWidth`, `ignoreHeight`), saved transparent, which matching skips: map pins alike but for their timers'
  digits all match one picture. `replace_picture` takes the same box, so a recut keeps its name and uses.
- **The assistant can wire a card's switched-off route.** `connect` and `disconnect` say that the outcome
  `DISABLED` is where the run goes when a card is switched off or has no body yet.
- **A reloaded plugin rejoins the game.** After Studio reloads the SDK in place, the assistant's tools and
  `launch_game` join the private display the hand-off still names, so the game launched before keeps answering.
- **The assistant's guide says to survey a screen first.** Name every input and read its help before following
  one, and use the game's own shortcuts (Auto, x10, Max, Claim all) before a loop that repeats a click.
- **The assistant automates a game by a protocol in six stages.** The stages are Setup, Discovery, Build,
  Trial, Tuning and Upkeep, each with its own exit check.
  - The plugin's guide now holds only the bot's shape and one line per stage.
  - The new `read_guide` works out the stage the bot is at: its home and popups methods first, then each
    screen's `Stage:` line in its notes. It answers with that stage's steps only, and with where each screen
    stands; `read_guide stage=2` gives another stage's steps.
  - Discovery maps every way out of home before surveying any screen, then gives each input a kind. Each
    entrance is cut the first time it is on screen and the Map written every few entrances, naming its
    picture: on Firestone the assistant mapped a dozen entrances keeping them in the conversation, and a
    side-column icon was gone before it came back to cut it.
  - A body calls a feature `LOCKED` only on a lock picture cut during Discovery. With neither the entrance nor
    a lock in view, the step fails.
  - Trial runs each activity from three states: work to do, nothing to do, interrupted.
  - `connect`'s outcome says that, from an activity, a new name adds that outcome to its enum.
- **The bot's notes on its game (`GAME.md`) are the SDK's.** `read_notes` and `write_notes` moved here from
  Studio, and a new file says its shape: a `Map` section, then one section per screen with its stage, marker,
  unlock and inputs. The SDK now depends on commonmark 0.21.0, the version Studio has.
- **The assistant's guide says what a click costs.** Each click pauses `found_delay` (500 ms by default); a bot
  whose steps prove themselves by a picture can lower it with `set_setting found_delay 150`.
- **Scroll and drag on pictures.** `ImageScroller.scrollAt(picture, notches)`, `drag(picture, dx, dy)` (a
  fraction of the game's window) and `drag(from, to)` find the picture, act on it and answer whether it left its
  place within the bot's patience (a twin further down the list does not count), so a list at its end answers false and a page loop is
  `untilFind(LIST_END, () -> ImageScroller.scrollAt(LIST_ITEM, -3))`. An emulator swipes. The assistant's
  `scroll` takes a picture as `click` does.
- **`ImageFinder.whileFindCompare(good, bad, found -> …)`.** `whileFindAny` for pictures with look-alikes: each
  pass hands the action the frame's `Matches` of the good pictures that win over every bad one there (so
  `found.get(X)`, `ImageClicker.clickLast()` and `clickAllLast()` work, the last skipping every grey twin), and a
  loop over lit Claim buttons stops at the greyed-out ones. Matching ignores colour, and a grey twin scores just over the confidence a run needs.
- **`crop_picture` names the look-alikes.** A cut that a run would also find elsewhere on the screenshot says
  where and how well, and points at the compare forms.
- **The guide asks for foolproof bodies.** The assistant writes a body out of the loop methods that take a
  lambda (`whileFindAny`, `whileFindAll`, `ifFindAny`, `untilFind`, `whileFindCompare`), with its logic built
  from the `Matches` each pass hands over. It clicks pictures, never a `Spot` or x, y. It proves each step with
  a picture of its result, never `Screen.waitStable` or `Wait`.
- **The assistant changes a card.** New tool `set_activity` sets an activity's body (`Research::body`, refused
  unless the bot has that method returning the activity's enum), its line, and whether it goes home first,
  checks popups or may be switched off by the runner; what it leaves out stays. Before, a card added without a
  body could never get one over MCP (`FlowEdits.setCard`).
- **The assistant tags pictures.** New tools `list_tags`, `tag_pictures`, `untag_pictures`, `set_tags`,
  `declare_tag`, `rename_tag` and `delete_tag` make every edit 🖼 Manage Pictures and its tag manager make;
  `crop_picture` takes `tags` and `list_pictures` shows them. Only a declared tag is accepted (a refusal
  names the ones there are), and an activity's own tag is neither renamed nor deleted. The guide says to cut
  every picture a screen offers in one visit, the button's image rather than its label, and tag each.
- **`crop_picture` and `replace_picture` refuse a box that moves.** The cut is matched as a run matches it
  (`ImageFinder.bestMatch`) around its own place on three live frames over a second; a score under the bot's
  confidence (an animation, a counter, or the screen moved since the screenshot) refuses it, so no picture is
  saved that matches only the moment it was cut.
- **The SDK tells the assistant how its bot is laid out.** Its guide (`SdkAssist.GUIDE`, given through the
  contract's `assistantGuide`) says a bot is activities and a flow: one activity per chore returning its own
  outcome enum, the order of chores in the flow, navigation in the home method, and pictures named per idea and
  place. Studio gives it to the assistant at connect. It also says a step that repeats is one call
  (`ImageClicker.clickAll`, `ImageFinder.whileFindAny`, `untilFind`, `ImageWaiter.waitAndClick`), not a loop block.

- **The assistant acts on the game and reads it as text.** `click` (a point or a picture), `key` and `scroll` act
  where the look tools look, wait `settle_ms` (800 by default), and answer in text: the box that changed, the
  pictures a run would find after, and the text that appeared or went there — an image of the changed part only
  with `show`. `describe` is the same look without an action: the pictures on screen and every line of text with
  its place. On the user's own desktop they refuse unless the call says `desktop: true`; an emulator takes a click
  only. Before, every step the assistant wanted to see cost an edit, a try and a screenshot.
- **Two assistant tools for the launch.** `list_games` lists the games this computer's launchers installed,
  each with the target `set_launch_target` takes, so an assistant no longer has to know a Heroic app name.
  `launch_game` starts the bot's launch target without running the bot: on this desktop, or in a private display
  when the settings say one, as ▶ Launch does. Given `seconds`, it answers once the window the bot looks at is
  open. With the game in a VM it refuses: a run starts the game there.
- **The assistant sees a game in a private display or an emulator.** `screenshot`, `which_screen`, `find_picture`,
  `crop_picture` and the other look tools read the private display this project's launch brought up (the game's
  window, as a run reads it), else a running emulator the capture source names, else the screen Studio watches.
  Before, they read only this desktop: with Firestone in gamescope they showed Studio's own window.
- **The Runner shows the game's launchers and window.** `launchTargets` is a public parameter of the new type
  `Launcher` (`List.of(Launcher.of("heroic:43d4…"))`), and each one opens 🎮 Game to pick another. The capture source
  is a public parameter too, `Sdk.captureSource` (was the method `captureSource()`), picked with the 🎯 source
  tiles. Both sit under *Game*. A bot whose `Sdk.java` still has the method: pick the window again, which writes
  the field, then delete the method. The window tiles list the most recently opened window first.
- **▶ Launch beside each launcher.** In the Runner (and 👁 Preview) and the Parameters window, each launcher has
  a ▶ Launch button that starts its game without running the bot, in the display the bot's settings say, so the
  game's window is open to pick as the capture source. It is greyed out, saying why, for a launcher this
  computer's system cannot start.

### Changed

- **🗺 Screens' picture window shows a picture or a tree's drawing, never a screen's shot**: a shot is shown big on
  the Screen tab's board, and a picture's "← <screen>" goes back there. The screens doc (`docs/architecture/screens.md`)
  has a *By hand* section: the outline, the board, Live and ❄ Freeze, the cuts and each input's editor.
- **JavaFX 27** (2026-10-18), from 25.0.4, the contract's version, for the slot editors. JavaFX 27 needs Java 25.
- **`edit_map in_strip` is `edit_map group`.** A strip is `group` with kind `strip` (the default) and its notches.
- **`Screens.java` lists its screens one line each.** A line shows the screen's marker, name, how far Discovery got
  and *Open in 🗺*; its ▸ (or a click on the name) opens the shot, the way back, the looks, each input, the debts and
  the notes. A screen opened stays open across edits until Studio closes; a new one starts shut.
- **Each screen is a class of its own** (breaking). `Screens.java` holds `public static final class Market extends
  Screen` and its one constant, `public static final Market MARKET = new Market();`. Its inputs are its fields, so a
  body names an input of that screen only: `Screens.MARKET.beerBuy`. The rest of the screen is one chain its
  `setup()` returns: `Setup.named("Market").markers(…).from(HOME.market).back(MARKET.close)`. The map reads each
  setup once every constant is set, so a screen names any other's inputs, whichever is declared first.
  - `Input` is a sealed interface of three: `Button.of(picture)`, `Hotkey.of(key)` and `Strip.of(Scroll.wheel(-5),
    List.of(…pictures))`. A strip lists its buttons by their pictures; each button is a field of its own. A strip's
    traits are its members' defaults: `.sometimes()` on it makes each member come and go.
  - A button's other looks are `.looks(List.of(Look.of(picture, State.DISABLED)))`, which was `variants(Variant…)`.
  - A button the screen shows more than once is `.repeated()`, one input for all its copies. The copy is picked by
    `Pick` (`first`, `nth`, `each`, `untilNone`) along an `Order`, the old `Direction` back: the four sides, the four
    corners and `CENTER`. A way through one copy is `Way.of(MISSIONS.go).pick(Pick.nth(2, Order.NORTH))`, and the
    tree's way `.from(…).fromPick(…)`. `nth` and `each` on an input are gone.
  - An input keeps only what changes a walk or Discovery: `.tried()` (Discovery tried it and it opened no screen),
    `.leaves()` (it goes to a screen reached otherwise) and `.info()` (it only tells: tried last). `Did` and `Kind`
    are gone, with no `Purpose` in their place: what an input did beyond that, or what it is for, is not written.
    try_input takes `info`, edit_map's `set_input` takes `did` (`tried`, `leaves`, `untried`) and `info`, and its
    `in_list` is `in_strip`. A 🗺 card no longer counts chores.
  - `Navigate.to(Screen)`, `isOn(Screen)` and `where()` take and give the screen class. `GameScreen`, `ScreenList`,
    `Variant` and `Kind` are gone, with no conversion: Studio's upgrade repairs what a bot names.
- **A strip scrolls by its own numbers.** `Scroll` is the wheel, `Scroll.wheel(-5)`, or a drag,
  `Scroll.drag(Order.NORTH, 300, Duration.ofMillis(400))`, for a list that takes no wheel. Its links say how the
  strip behaves: `.step(px)`, how far its members move on one scroll; `.settle(Duration)`, the longest it is looked
  at to hold still; `.most(n)`, the scrolls each way (`Scroll.MOST`, 8, by default).
  - A strip not measured yet keeps the old numbers: looked at for up to 3 s (`Scroll.SETTLE`), every 400 ms. A
    measured one is looked at every sixth of its settle, from 100 ms, so a fast list is judged sooner and a slow one
    is let start late.
  - The end of a strip is a scroll that moved its members less than a quarter of its step: a list that bounces a
    few pixels at its end is no longer taken for one still scrolling.
  - try_input measures a strip whose scroll moved the screen. It scrolls once more and times it: the members'
    distance is its step, and the time they took to hold still, half again plus 200 ms, is its settle. A strip
    edited again with the same wheel keeps what was measured.
- **`Screen.waitStable` and `Screen.waitChange` are `ScreenWait.waitStable` and `ScreenWait.waitChange`**
  (breaking): `Screen` is a screen of the map now.
- **No `@ReplacedBy` pointers.** `BotSettings.debug()`/`debugOff()` and `Flow.Step.checksPopups()` stay
  `@Deprecated` without one, and `ApiPointersTest` is gone: a bot carries a removed or reshaped SDK element over
  with its own `@Migrate` rule (contract 0.10.0).
- **Activities run on the map.** An activity's body opens with `Navigate.to(Screens.X)` and does its chores on X;
  the guide, `read_guide`'s Build stage and the gamebot template's Collect say so.
  - When a step of an activity throws `BotStuckException` after its `Navigate.to` arrived, the run walks back to
    that screen and runs the activity once more, before the run's home. A body that reached no screen, a walk back
    that does not arrive, and a second stuck step go on to the home recovery as before.
  - A run with no home method walks to the map's root screen, the first one reached from none (`Navigate.to`),
    and the assistant's Setup stage counts such a map as a way home.
- **Popups come from the map** (breaking). `Run.popups(…)` is gone, and with it the Activity Flow window's Popups
  section and `edit_flow`'s `set_flow_method popups`; `PopupGuard.install` and `uninstall` are gone too.
  - Before every vision step, the guard closes each popup screen of the bot's map (`GameScreen.popup()`) that
    shows, by its way back: a close button, or the choice that closes it. It waits for the popup's markers to go,
    presses Escape once if they stay, and stops the run as stuck if they still do. A map with no popup costs
    nothing.
  - A wait that times out on no screen of the map tries the map's close buttons; a `Navigate` walk that finds none
    looks twice, then tries them and Escape. The run's trace then warns that an unmapped popup covered the screen, to map it in
    Upkeep.
  - A bot whose `Sdk.run()` still says `.popups(…)` no longer compiles: Studio's upgrade resets its run. Map each
    popup instead (`crop_pictures` with `popup` and `back`), then set the home again.
- **A screen is told by a set of markers** (breaking). `GameScreen.marker(…)` and `ScreenVariant.marker(…)` are
  gone. In their place:
  - `.markers(List.of(A, B))`: the game shows the screen when all of them show.
  - `.absent(List.of(C))`: none of them may show either.
  
  This tells apart screens that share a title or a frame, such as a window's tabs or two dialogs of one style. One
  marker is a list of one. When two shown screens neither hides, the one told by more markers wins. A map written
  with `.marker(X)` no longer compiles: Studio's upgrade resets it and marks it `@Refactor`, so cut its markers
  again.
- **Discovery writes and checks marker sets.**
  - `crop_pictures`' `marker` is `set`, `add` or `absent` (no longer `true`). Several boxes with `set` make the
    screen's set together, `add` keeps the set and adds one, `absent` adds a picture the screen never shows; a set
    replaced by one picture says what it replaced.
  - A set another screen's shot shows too (every marker found, no absent picture) is put back, naming that screen and
    its markers the screen's own shot lacks, to cut as absent. An absent picture the game shows on the screen now is
    refused.
  - The screen's shot is taken once its whole set is written.
  - `edit_map` gains `add_marker` (with `absent`) and `remove_marker`, by the same `ScreenEdits` methods as
    🗺 Screens. The panel lists the markers and the pictures a screen never shows, each with ✕; ✂ Cut marker adds one
    to the set.
  - `read_map` says when a screen's shot shows a picture it never shows.
- **The screen map walks more surely.**
  - **A way does what its screen's input says now.** A way into a screen keeps a copy of the input it was found
    by. A look, a lock or a `when` put on that input later now applies to the way too: the walk reads the
    screen's own input. New ways store only what is done and on what (`Input.click(Pictures.X)`).
  - **A panel over the screen it was opened from is the screen shown.** This now also holds for a panel opened
    through an `alsoFrom` way, not only for the screen it was first found from.
  - **A way back arrives wherever it lands.** Closing a screen opened from another screen than its first one
    goes back to that other screen. The walk now goes on from there instead of waiting out the step.
  - **A popup's inputs are tried whenever it shows.** They no longer wait for a branch of the tree.
  - **A marker the screen says it cannot have is owed no more.** With `owes("marker — every icon here
    animates")`, Discovery can end.
  - **The run bar and 🗺 Screens follow the run's screen by its constant.** Two screens with the same name no
    longer light the wrong card. The screen a walk starts on is told too, and so is the screen `where` finds.
  - **A screen with no marker, over the screen it was opened from, is reached.** Before, the walk read the
    screen under it and did the same input again.

- **Discovery records what an input did more surely.** These changes are to the assistant's map-building tools:
  - **Closing a panel is its way back.** The screen under a panel often shows its marker under the panel too.
    try_input now reads which screen the game is on the way a walk does. Closing a panel to the screen it was
    opened from is recorded as the panel's way back, never as a new screen ("Close x"). The game then goes back
    up when the panel is finished.
  - **A screen covered by a panel is not the screen.** try_input on Tavern while Info luck is open over it first
    closes Info luck; an input is never recorded on a screen a panel covers.
  - **A popup stops try_inputs.** The buttons after it are left for after the popup is closed.
  - **A button's usual look names no look.** The way opened by clicking a button's usual picture is taken
    whatever the button looks; only a click on one of its other looks (a badge) names that look.
  - **A scroll keeps what was said of the input.** A list cut as an input that comes and goes, with a kind or
    with looks, keeps them once scrolled. A scroll that reached the list's end finishes the screen as a click
    does, and a way back ends with what is left on the screen.
  - **An input tried again keeps one result.** An input once recorded as changing the screen in place, which
    now opens a screen, is no longer both.
  - **A hotkey needs a name only when it opens a screen.** One that changes the screen in place is recorded
    without `opens`. 🗺 Screens' ▶ Try asks the name of the screen a hotkey, or a `close_x` picture, may open.
  - **not_a_screen takes back every way in.** Each `alsoFrom` way into the screen is recorded as changing its
    screen in place too, so trying it again does not bring the screen back. It no longer guesses the way in
    from a picture's name.
  - **Parameters that were refused or ignored now work.**
    - crop_picture with `marker` and `popup` on a screen the map has makes that screen a popup.
    - crop_picture with `screenLook`, `marker` and `when` says when that look shows.
    - crop_pictures takes `sometimes`, the boxes that come and go.
  - **A screen's name may hold any character but a line break.** Colons, `#` and `›` were refused while notes
    were kept in GAME.md.
- **A picture only the map uses goes back on the map when its delete stops.** delete_picture, and 🖼 Manage
  Pictures' Delete, took the picture off the bot's `Screens` before deleting it. When the delete stopped (another
  use was found, the constant could not be removed, or the user cancelled), the map stayed without it. It is now
  put back. delete_picture says which screens the picture left, and with `pointUsesAt` the map's uses look for
  the other picture instead of being dropped.

- **Discovery is faster.** These changes are to the assistant's map-building tools:
  - **Goes back up by itself.** Once nothing on a screen is left to try, try_input walks the game back up to the
    nearest screen that still has inputs to try. It uses the screen's way back first, then the bot's `close_x`
    picture when it shows, then Escape, and checks that screen's marker. Pass `stay: true` to stay on the screen.
    go_to_screen also tries `close_x` before Escape.
  - **New `try_inputs`.** It clicks several of a screen's buttons in one call, in order, and stops at the first one
    that leaves the screen or is refused.
  - **Shorter waits.**
    - An input that moves nothing on the screen is waited on for 2 s instead of the full 5 s.
    - What moves on a screen by itself is read once, then reused for that screen's inputs for 30 s.
  - **Faster `crop_pictures`.** It checks whether the boxes hold still against one 1 s watch of the screen, instead
    of a 1 s watch for each box.
  - **Timing log.** Every tool call writes a row to `target/botmaker-runs/tool-times.tsv` in the bot's folder, with
    the time spent in each part of the call.
- **🔀 Activity Flow's Auto-arrange and wires use the toolkit's graph layout**, the one 🗺 Screens draws with
  (`LayeredLayout`, `Routes`). They were lifted from the flow editor, so a flow arranges as before; the flow
  editor keeps no copy of its own.
- **crop_picture no longer tags a picture with its screen's name.** 🖼 Manage Pictures groups it under its
  screen instead.
- **A picture's tags are in the bot's Java; `templates.json` is gone.** A custom tag is a constant of a new
  `Tags` class (`@SdkValue(SdkValue.Id.TAGS)`, `public static final PictureTag UI = PictureTag.named("UI")`), and a
  picture names its tags and its activities on its own constant: `new ImageTemplate("…").tags(List.of(Tags.UI))
  .activities(List.of(Activities.Collect.class))`. So a tag is renamed with every picture carrying it, an
  activity's group follows the activity's enum, and a picture's tags go with its constant when it is renamed,
  recut or deleted. 🖼 Manage Pictures, its tag manager, the tag pickers and the assistant's tag tools read and
  write these. Nothing reads `src/main/resources/images/templates.json` any more: a bot's old tags are not
  carried over, and the file can be deleted. A `.bmtemplates` archive carries the pictures only, and an import
  skips an older archive's `templates.json`. A picture may now be called `templates`.
- **Discovery explores every screen the same way, one screen to its end at a time.** The guide's Discovery steps
  are one algorithm for every screen: cut every input on it (buttons, icons, tabs, toggles, arrows, list items and
  the lists that scroll), try each, and explore a screen an input opens to its end before the next input of the
  screen it was opened from. try_input refuses a screen while one reached from it is unfinished (it used to
  refuse going down before the screen above was finished). It takes `scroll`, notches over a picture, so a list is
  an input untried until scrolled; a scroll is recorded as `scrolled N` and never decides a screen's shape. When a
  screen's last input is tried, it asks once whether every list was scrolled and every tab opened.
- **`Screen.waitStable` and `Screen.waitChange` see a change of colour, not only of brightness.** They and the
  assistant's click, key and scroll now judge a change by one rule: a pixel moved when one of its channels moved by
  24 of 255 or more, a frame changed when more than 0.5 % of its pixels did, compared every 2 pixels (coarser past
  1920), each row read in one call. A red button turning a green of the same brightness now counts, where the
  bot's waits missed it.
- **`clickCompare`, `clickAnyCompare` and `clickAllCompare` match as `findCompare` and its forms do**: they
  share one compare, so their matches show on the run overlay like a find's. A picture that cannot be loaded is
  now a miss there, as it already was for `findCompare` and `clickBest`, not an exception.
- **The assistant checks a cut without a temporary file.** crop_picture's look-alike and still checks match the
  cut from memory (`ImageTemplate.of`, hidden from the palette) instead of writing a PNG to the temp folder.
- **`main` is `Bot.runFlow(Sdk.class)`.** The run reads its parameters `flow`, `doSetup` and `skip` off
  `Sdk.java` by their marks, as it reads the launchers and the capture source, so nothing in `main` is wired by
  hand. `Bot.runFlow(Sdk.flow, Sdk.doSetup, Sdk.skip, Sdk.class)` is gone: a `main` still calling it no longer
  compiles, and the fix is to drop the first three arguments.
- **Popups are handled in every activity, by one method of the bot.** `Run.popups(Gamebot::clearPopups)` in
  `Sdk.run()` names it, beside home and setup; `Bot.runFlow` installs it and the SDK runs it before every vision
  call of every activity, so no body mentions a popup. The flow canvas has a Popups section and
  `sdk_set_flow_method` a `popups` choice. The per-card `.checksPopups()` switch is gone: it is kept, deprecated,
  as a no-op so a flow written with it still reads, and Studio no longer writes it; the card's "Check for popups"
  tick went with it. A body that works through a popup-shaped screen switches the guard off around that step
  with `PopupGuard.enabled(false)`.
- **A frozen game is seen, by each loop.** A vision loop acts every round, so it compares each round's whole frame,
  as a small grey thumbnail, with the last: a frame still for `BotSettings.frozenAfter` (60 s) throws
  `BotStuckException` before the loop has run its rounds out, and the run recovers (home, else a restart). Each
  loop watches its own frames: a still screen outside a loop, which the bot only watches, is never frozen. Bot
  Settings and `sdk_set_setting` (`frozen_after`) set it. The watchdog's count of the same match between
  activities stays.
- **A recovery restarts the game only when home cannot be reached.** A stuck or crashed pass runs the home method;
  the game restarts only when that throws (its loops ran out), not after every recovery. A setup still owed runs
  once home is reached. A cold start that fails restarts the game at once.
- **A vision loop ends.** `whileFind`, `whileFindAny`, `whileFindAll`, `whileFindCompare`, `untilFind`,
  `untilFindAny` and `untilFindAll` throw `BotStuckException` after `BotSettings.maxRounds` rounds (50), and the
  run recovers through the home method: before, a loop whose action changed nothing ran for ever, unseen by the
  watchdog, which checks between activities. Each round gives its action `BotSettings.patience` (3 s) to show: an
  until-loop looks for its picture every 100 ms before acting again, a while-loop waits until what it acted on
  changes before it looks again. `untilFind(picture, Duration, action)` sets its own patience. Both settings are
  in Bot Settings and `sdk_set_setting` (`max_rounds`, `patience`). A body drops the `ImageWaiter.waitFor` it
  carried after an action only as a pause.
- **The assistant's finds answer in text.** `find_picture`, `which_screen`, `wait_for_picture`, `find_text` and
  `find_color` give the places and scores as text and add the boxed screenshot only with `show: true`; a whole
  `screenshot` fits 768 pixels instead of 1024. Images were most of what a session with the assistant cost.
- **A game window's lookup is traced when its answer changes.** Every capture resolves the window, so the trace
  said `window … -> Firestone` once per look; it now says it once, and again only when the window opens, closes
  or changes.
- **A window is found by its class, never by its title alone.** `CaptureSource.window(windowClass, title)`
  replaces `window(titleSubstring)`: the class is X11's `WM_CLASS` (a Windows program's file name, a Mac app),
  and the title is written only when that class is one many programs share — Heroic's Firestone is
  `window("steam_app_0", "Firestone")`. 🎯 Capture Source writes both from the window picked, shows each
  window's class, and leaves BotMaker's own windows out; `set_capture_source` writes the open window of exactly
  that title (no nearest title any more: "Firestone" found Discord's channel), and `list_windows` prints classes. A bot's old `window("Firestone")` now names a class nothing has:
  pick the window again. Why: on 2026-10-13 Studio's "BotMaker Blocks - Firestone" was taken for the closed game,
  the launch was skipped and the bot clicked in Studio.
- **🔀 Activity Flow undoes through Studio.** Each action on the canvas (a link, an unlink, a switch, a start, an
  add, a delete, an arrange, a drop after a drag) saves at once, with its enums, the run and the card positions, as
  one step of Studio's undo named for it (*Link Collect to Sell*, *Move 3 cards*). The 400 ms autosave delay and
  the window's own undo are gone. ↶, ↷, Ctrl+Z, Ctrl+Y and Ctrl+Shift+Z take back the last step whoever made it,
  the code editor's too, and the window then reads the flow again, keeping the flow shown, the card picked and the
  view. A rename of a card or an outcome is undone like any other step: it no longer greys the arrows out. A
  description is saved when its field is left or Enter is pressed, one step per description.

### Fixed

- **A tree that glides late is measured, not taken for its end.** try_input's scroll over a node, and
  `Navigate.press` walking a tree, look at the view at least twice after a move. They wait for its nodes to leave
  the place they held before. Looking at sixteen nodes took 11 s, so the first look ran past the settle time and
  still showed the view before it moved.
- **A look cut wider than its button says where the button is.** A node's maxed card, cut whole, is moved back to
  the node's own place by where each was cut. A tree's offsets and a click land on the node whatever look it shows.
- **A look beats the usual picture on a tie.** A button's usual picture cut in some state matches that state as
  well as the look does. The usual picture is now taken only when it matches better by more than 0.02. A maxed node
  scored 1.00 both ways, and was pressed.
- **A screen is found in a window of another size or shape.** A marker's slack round where it was cut now grows
  with the window, as its place does. When no screen shows where its markers were cut, the screens one step away
  are looked for over the whole window.
- **`Navigate.press` says LEFT when the game stays put twice.** A press the map says leads away, pressed twice with
  the game still on its screen, no longer reports DONE. A screen's way back, pressed, is DONE when the game lands on
  a screen it is opened from, no longer LEFT.
- **Discovery no longer writes a strip's scroll as 0 px.** A scroll that carries every member out of view leaves
  the strip unmeasured.
- **`Screens.java` opened slowly on a big map.** Each screen's card read the whole map twice, so a map of 45
  screens took over 30 s to open. Every card drawn in one go now shares one read (about 0.5 s on Firestone), and
  the shots and thumbnails load in the background. Moving to another screen in the open file reads nothing again.
- **A picture and the 🗺 side panel read every picture.** Where a picture was cut is now read from its own
  constant, and the panel reads only its screen's pictures.
- **🗺 Screens read the whole map every 1.5 s.** It now reads again only when `Screens.java` was written, and
  every 30 s whatever the file says; a recut picture or a new shot still shows at once.

- **A run in the private display found no game window.** A bot whose capture names gamescope's window
  (`CaptureSource.window("gamescope", "")`, as on the desktop) looked for it inside the private display, where
  gamescope is the display itself, and every capture failed. A pinned window the private display lacks now stands for
  that display's game window.
- **Walks tell screens in a few seconds.** Each look matched every screen's markers over the whole frame: 45 markers,
  11 s per look on Firestone. Markers and popups are now looked for near the place they were cut (`Reach.findEachNear`,
  60 px), and the screens one step from where the game was are looked for first; every screen only when none of them
  shows. A walk step went from 11–22 s to about 4 s.
- **A walk tries another way before searching a column.** A list member that comes and goes, out of view, was taken
  as the way and the list searched both ways (about 35 s) before another way was tried. The walk now plans first with
  the ways in view or always there, and searches a list only when no other way is open.
- **A picture goes on a screen only where the game shows it.** A picture keeps one place, true on every screen that
  uses it:
  - `place_pictures` and a `crop_pictures` box with only a name look for the picture on the game first. Found away
    from its place, a copy of its own for that screen is cut where it sits (`close_x_all_war_machines`) and put on
    instead. Not found, the call is refused. While the game shows another screen, it is put on unchecked and the
    reply says so.
  - `crop_pictures` refuses a new box for a screen while the screenshot shows another screen of the map (a cut on
    Map noted on Home). A call with a marker box passes: it starts the screen or recuts its marker.
- **A screen's shot shows the screen.** The shot `try_input` saves when an input opens a screen is a draft, the frame
  right after the click (Firestone's Arena replay kept its VS splash). Cutting or placing the screen's marker replaces
  it with the frame the marker shows on. 🗺 Screens' *Take shot* and the shot a walk retakes on arrival are taken
  only while the screen's marker shows; otherwise the shot is kept and the reply says why.
- **The map says what a screen's shot does not show.** Each shot is checked against the pictures its screen names.
  `read_map`'s *What the map cannot do* lists:
  - a shot without its marker;
  - a picture away from its place, with how far: `close sits (+48,0) from its place on its shot`;
  - a picture not on its shot.

  A picture that comes and goes, or a look's picture, is one note per screen. In 🗺 Screens each box is drawn where its
  picture is on the shot, dashed when that is away from its place. A picture not on the shot is listed under it, and
  its row says *not on shot*. The check runs off the window's thread and is kept until a shot, a picture or a place
  changes.
- **The big screen view follows a click.** Clicking a box in 🗺 Screens' big view that opens another screen now
  shows that screen big as well as selecting it, with *← <the screen it came from>* to go back.
- **`edit_map` asked for what the map already says answers plainly**, *Nothing to change: the map already says
  so.*, instead of an error. What it will not write (a name taken, no such way) is still refused, and the
  window's hand edits say those as *Not written: …*.
- **A scroll whose list carried its picture away says so.** `try_input` with scroll, its picture gone while the
  screen still shows, answers *The scrolled picture … moved off its place* and asks for a picture that stays put,
  instead of *left the screen, or covered it*.
- **The guide says a tab with its own title and inputs is a screen of its own**, and that a picture shown elsewhere
  on another screen gets that screen's own copy.
- **Discovery no longer stalls or files a way wrong** (Firestone, 2026-10-16):
  - A screen whose way in comes and goes (Engineer's Home button, shown only while tools wait) holds nothing back
    while that button is hidden, and its branch never blocks another.
  - Every screen with a way into a screen counts as its parent, not only the first.
  - An input that opens a screen mapped earlier records the way in, its branch moved above the screen it opens,
    instead of "leaves".
- **`crop_pictures` takes a box with only a `name`**: it notes a picture cut earlier on the screen (marker, way back
  or input) as it is. A box of some but not all of x, y, width and height refuses the whole call.
- **The assistant's screen checks are faster**: markers are matched in one batch (`which_screen` 6.9 s → 5.8 s), and
  a click's reply skips pictures with no place (1.3 s → 0.5 s).
- **A walk takes a screen's shot once a session**, not on every arrival: each 1–3 MB shot was a new file that
  Project History hashed and kept on every write.
- **`launch_game`'s reply** no longer explains a resize gamescope does not do, and its wait is timed as waiting.
- **🗺 Screens' window, fixed throughout.**
  - A way back of no input of its own (a close button, then Escape) no longer breaks a click or a right-click on
    its link: it says it is the default way back.
  - A card's shot follows a retake: the side panel drawing the new shot no longer hides it from the cards.
  - The boxes on a shot sit on their inputs on any screen shape (16:10, portrait), a cut on a frame of another
    shape letterboxed, not only on 16:9.
  - ▶ Try and a box clicked on a shot shown big act on that shot's screen, not on the one picked since.
  - Deleting the last screen clears the map (an empty read twice running); one that will not read keeps the last
    drawing.
  - 🗺 Screens opened again, from the toolbar or a `Screens` constant, brings the project's open window to the front.
  - Notes being typed survive a redraw, and the panel draws again when a shot, a cut, the way back or a look
    changed, at the panel's own width. The panel says the stage the notes reached, as the card does.
  - The `Screens` constant view reads the map once, and a map that will not read draws the slot as written.
  - A double-click on a screen with nothing below it no longer folds it; a screen picked by Find, a run or an input
    opening it opens the folds above it.
  - Pictures and shots read are kept to 400, and a picture recut by crop_picture is read again.
  - After another project opens, the old window's panel is off.
  - read_map says a first screen's other ways in.
  - A popup with nothing cut is finished on its card as Discovery counts it: its default way back is its way out.
  - The card, the panel, the constant view and read_map say a screen's pills from one list; an input's row counts it
    tried as the card's ring does.
- **🗺 Screens by hand** (the toolkit's `GraphCanvas`): the wheel zooms without Ctrl; Fit centres the map in a
  wide window; cards are dragged, one or several (Ctrl+click, or a box drawn on the empty map); a card's menu closes
  on a click elsewhere. A moved card keeps its place in `Screens.java`: `GameScreen.at(Point)`, the corner of its
  card, which no run reads. The first move pins every card where it is, so the map reopens as it was left whatever
  the window's shape; a screen added later is placed by the layout until moved. **Tidy** (after a confirm) takes
  every corner out. A drag, however many cards it pinned, and Tidy are each one step of Studio's undo.
- **↶ and ↷ in 🗺 Screens** are Studio's own undo (`StudioServices.history()`): the toolbar buttons, Ctrl+Z, Ctrl+Y
  and Ctrl+Shift+Z take back or do again the last step whoever made it, a map edit or a code edit, and each button's
  tooltip names that step (*Undo: Move 3 cards*). A map edit is named for its screen (*Edit Shop*, *Add Shop*,
  *Delete Shop*); a new screen and its entrance on the parent are one step.
- **🗺 Screens' small gains.** The Result and Kind menus tick what the input is now; New screen from here offers the
  screen's looks' inputs too; a link shows the look its button must have; the hand menus are off while a try or a
  walk runs.

- **try_input waits for a screen slow to draw.** A small first change (a button's press, the background swaying)
  ended the wait before the screen it opens showed, and the input was noted as changing the screen in place.
  While the screen's marker still shows, the tool now reads on for up to 2.5 s more.
- **A picture shared by two threads is decoded once.** `ImageTemplate` loads its pixels under a lock, and two
  first looks at the same file keep one copy in the picture cache instead of the second replacing the first.
- **Two `Untried:` lines in a screen's notes are read as one.** A section written by hand with a second line had
  its names never offered nor tried; the next write leaves one line.
- **Running one activity goes home first when its card does.** Studio's ▶ Run on an activity and the assistant's
  `run_activity` ran its body on whatever screen was up; `Bot.trial` now runs the bot's home before it when the
  activity's card says `goesHome()`, as a run would.
- **The assistant's click, key and scroll wait for the game to answer.** They waited a fixed 800 ms and said
  "nothing changed" when a game took longer, as Firestone takes seconds to open a screen. Now they read the screen
  until it changes and holds still, or 1.5 s after it first changed for a screen that never holds still, up to
  `settleMs` (5000 when left out, at most 10000). The guide also
  says how a home method finds home: by a picture no other screen shows, Escape until it shows, then clearing
  the popups.
- **What moves on its own is not the game's answer.** On a screen that animates by itself (Firestone's swaying
  home), click, key and scroll took that motion for the answer and returned the screen from before the click.
  They now read the screen twice more before acting and ignore what moved in between, about 0.4 s per action,
  and stop waiting early only once 3% of the screen changed: a smaller change is told at the end of `settleMs`.
- **▶ Try joins the private display too.** A try, and the assistant's run_activity and try_statement, looked for the
  game's window on the desktop while the game ran in the private display, and found none. A try now joins the
  display it is offered, as a run does, and still launches nothing.
- **Waiting for a picture is no longer "stuck".** The watchdog counted every miss as the same "miss", whatever the
  picture, so an activity polling for a minute (a boss fight running its course) was recovered, and the recovery
  restarted the game. A miss now ends a run of repeats; stuck is the same picture found at the same place over
  and over, a click that changes nothing.
- **A run joins the private display ▶ Launch brought up.** Since ▶ Launch moved into the SDK plugin, Studio's
  hand-off offered the run nothing (the plugin's session is on its own class loader), so the run started a second
  display and the single-instance launcher refused it (Heroic) or sent the game to the first. The launch now offers
  its display to every later run as run properties (`botmaker.session.display`, `.window`, `.owner.backend`); a
  run joins it while it answers.

- **1.4.3 never built.** Its pom pinned botmaker-shared v0.2.4, a tag JitPack never built (Maven Central's 429),
  and it needs shared's `LaunchSpec.runsOn`, which no shared release had. This release pins shared 0.2.5 and is
  1.4.3 otherwise: everything listed under 1.4.3 is in it.

## [1.4.4] — 2026-10-12

### Fixed

- **1.4.3 never built.** Its pom pinned botmaker-shared v0.2.4, a tag JitPack never built (Maven Central's 429),
  and it needs shared's `LaunchSpec.runsOn`, which no shared release had. This release pins shared 0.2.5 and is
  1.4.3 otherwise: everything listed under 1.4.3 is in it.

## [1.4.3] — 2026-10-12

### Fixed

- **A flow with an activity is saved.** Activity Flow said "Saved" while Studio refused the flow, so `Flows.X` stayed
  `Flow.NONE` and only the card's place and the activity's enum were written. A refused write now shows as *Not
  saved* with Studio's reason (the flow and its card places alike).
- **A new flow keeps `MAIN`.** In a bot with no flow yet, Activity Flow shows `MAIN` before writing it; creating
  another flow then made it vanish. `MAIN` is now written first.
- **Create method asks for a class and a name, not `Class::method` text.** Pick one of the bot's classes, or type
  a new name to create that class, then name the method: an activity's body, the way home and the setup alike.

### Build

- **JitPack builds with `.jitpack/build.sh`**, the umbrella's `tools/jitpack/build.sh`: Maven 3.9.9 and every
  dependency from Google's mirror of Maven Central first, with backoff and Maven's 429 retry, so Central's
  `429 Too Many Requests` no longer loses a tag. The statx shim moved into it.

### Added

- **🖥 Wait for the screen.** `Screen.waitStable(quiet, timeout)` waits until the screen holds still (a loading
  screen done, an animation over), `Screen.waitChange(timeout)` until it looks different (a click took effect).
  Narrow either to a region; noise and a blinking caret never count.
- **Hold a key or a button.** `Keyboard.hold(Key, Duration)` and `Mouse.hold(MouseButton, Point, Duration)`
  press, wait, and always release, even when the run stops during the hold.
- **A wait that times out saves what it saw.** In a run, a picture, colour, text or screen wait that times out
  saves the frame under `target/botmaker-runs/` (the search area boxed) and says so in the trace, debugging on or
  off. The assistant's `missed_frames` shows them. At most 20 per run, the last 5 runs kept.

- **🔀 Activity Flow edits every flow.** A picker at the top shows one of the bot's `Flows` at a time, and
  **Flow ▾** adds, duplicates, renames (every use too, `Sdk.flow` included) and deletes them. A flow the bot's
  code still names isn't deleted. Activities belong to the bot: **Add from another flow** puts an activity another
  flow runs on this canvas with its body, outcomes and switches, a card named like one gets the same, a rename
  reaches every flow and can't take another activity's name, and a flow dropping an activity leaves it to the
  others. A body and switches stay each flow's own once added. The assistant's flow tools take `flow` (`MAIN`, else the
  first, when left out); `read_flow` lists the flows; `add_flow`, `rename_flow` and `remove_flow` are new.
  Duplicated flows hold equal values until one changes: a parameter picking either is written as the first.

- **`flow`, `doSetup` and `skip` are the SDK's own parameters.** In `Sdk.java` each is marked with its id —
  `@SdkValue(SdkValue.Id.FLOW)`, `DO_SETUP`, `SKIP` — beside its `@Param`. Studio writes a missing one back, keeps
  its name, type and description, and lets the Runner and *Project ▸ Parameters* change its value only. A bot
  written before this keeps working: add the three marks, or Studio adds the three fields when they are missing.

- **The bot's screen size is Java.** `@SdkValue(SdkValue.Id.SCREEN) Size screen()` in `Sdk.java` is the size
  the bot's pictures were cut at; the first picture cut sets it. A private display is made at it, and a run
  resizes a window source to it at start, or says in the trace why the game shows another size.
- **A picture says where it was cut.** Its constant is written `new ImageTemplate("…").at(new Rect(…))`, plus
  `.in(new Size(…))` when its frame is not the bot's screen size; the matcher rescales against that size, else
  the bot's.
- **Named places follow the game.** `Spots.java` holds `new Spot(x, y)` and `Zones.java` holds
  `new Zone(x, y, w, h)`, in the bot's pixels from the game's top-left corner. `Mouse.click(Spots.CLAIM)` and
  `source.region(Zones.BAG)` place them on the run's capture source wherever its window sits, and scale them
  when the game shows another size than `Sdk.screen()`. `.anchored(Anchor.BOTTOM_RIGHT)` keeps one with a
  corner or edge on a game of another shape; the centre otherwise. `save_point`/`save_region` write them, with
  an optional `anchor`.
- **Numbers in a game's own font.** `Text.readDigits(source, Digits.GOLD)` reads a number with the font's
  digit pictures rather than OCR, as an `OptionalLong`: empty when no digit is there, or when a character the
  set lacks stands between two digits. `Digits.java` holds `new DigitSet("src/main/resources/digits/gold")`, a
  folder of `0.png` to `9.png`, scaled as pictures are. The assistant's `save_digits` cuts the digits of a
  number on screen into it, says which digits the set still lacks, and reads the number back. Digits shown
  under 12 pixels tall are enlarged, up to three times, before they are matched.
- **Several flows, and activities the runner may switch off.** A bot holds its flows as constants of
  `Flows.java` (`@SdkValue(SdkValue.Id.FLOWS)`, `public static final Flow MAIN = Flow.of(…)`), and
  `Sdk.run()` (`@SdkValue(SdkValue.Id.RUN)`) holds the game's home and setup, one each whichever flow runs:
  `Run.of().home(Gamebot::goHome).setup(Gamebot::setup)`. A card marked `.switchable()` ("Runner may switch
  this off" in the Activity Flow window) is one the person running the bot may switch off. Card positions are
  kept per flow.
- **What a run does is the bot's own `@Param`s.** `Bot.runFlow(Sdk.flow, Sdk.doSetup, Sdk.skip, Sdk.class)`
  replaces `Bot.runFlow(Sdk.class)`: `flow` is the `Flows` constant to walk, drawn in the Runner and the
  Parameters window as a pick among them; `doSetup` runs the setup first; `skip` is a
  `Set<Class<? extends Outcome>>` of activities switched off, each picked among the switchable ones. An activity
  in `skip` that this flow does not mark `.switchable()` runs anyway, and the trace says so.
- **A setup for the game.** `Run.setup(Gamebot::setup)` names the bot's own method that makes the game ready:
  its settings, including the ones a user chose in the bot's parameters. It runs after the bot starts the game,
  before home, when `doSetup` is ticked, and again after a restart when it failed. `Bot.stop("Set the game to
  windowed mode")` ends the run and tells the user what to change. The Activity Flow window picks the method as
  it picks home, and the assistant's `set_flow_method` sets either one to a method the bot has.
- **`KeySequence.Step` is `KeySequence.Press`**, so the palette has one `Step`, the flow's. A bot writes
  `KeySequence.step(…)`, which is unchanged.
- **An emulator shows the bot's screen size.** A run on an emulator sets its display to the bot's size with
  `wm size`, its density scaled with it, and resets both when the bot ends.
- **Another aspect ratio.** A picture on a frame of another shape is scaled by the smaller side's ratio, as a
  game fits its art, not by the mean; the run-start warning says when the shape differs.
- **Smaller images for an assistant.** `sdk_screenshot` fits 1024 pixels unless a `scale` is given, and a
  find's boxed image fits 768. Coordinates stay the screenshot's own pixels.
- **OCR on Apple Silicon Macs.** The jar carries Tesseract and Leptonica for `macosx-arm64` under
  `darwin-aarch64/`, beside the Linux ones (about 5 MB more). Leptonica is in it twice, under the name
  Tesseract links and the one lept4j asks for. Untried on a Mac; Intel Macs get none.
- The Remote Pilot finds `cloudflared` and `tailscale` where a Mac keeps them: Homebrew's and MacPorts' bin
  (a Mac app does not get the shell's `PATH`), and the Tailscale app's own CLI inside `Tailscale.app`.
- **A game VM on an Apple Silicon Mac** (shared's Tart). Bot Settings offers the desktop or a game VM, as on
  Windows, and *Set up a game VM…* asks only a name and a size: BotMaker downloads Tart and Cirrus Labs' macOS
  image for this Mac's release (about 25 GB), and boots it once. The game runs in macOS with a Metal GPU; the
  run, ▶ Launch game and *Open VM screen* work as on Windows (`SessionBootstrap.hasGameVms`). An Intel Mac, or
  one older than macOS 14, keeps the desktop only, and Bot Settings says why. The bot's `where` is kept as
  written there, for the bot on Linux or Windows. Untried on a Mac.
- **A Linux game VM on a Mac.** *Set up a game VM…* on a Mac offers macOS or Linux. Linux is Ubuntu for Apple
  Silicon: several bots at once, each on its own screen, 2D only. It comes with Canonical's Steam snap, which
  emulates Valve's x86 client and isn't supported by Valve. It has no Epic, as Legendary and Wine are x86. Its
  VM screen has *Start Steam here*. It has no *Copy a game from this PC*: a Mac's Steam games are macOS builds,
  which Steam in the VM would download again. Untried on a Mac.

### Changed (breaking)

- **Built on contract 0.9.0**: the SDK plugin addresses its values by declaration and `Member`
  (`ManagedSet`, `voidMethods()`), declares its flow's calls with `Held` parts and `builtFrom` instead of
  `List<Object>` builders, and keeps the launcher picker's history as a typed `RunProperty`. It needs a Studio
  hosting contract 0.9.0. The plugin parameters are `Param.Visibility.PUBLIC`.

- **What the bot launches and its game VM are the bot's Java, not this computer's.** `Sdk.launchTargets`, a
  `List<String>` parameter, lists the launchers the bot's author supports, preferred first (`steam:570`,
  `heroic:…`, an emulator app); each computer starts the first its system can launch, with no platform written
  anywhere. 🎮 Game puts a pick first, and *Clear* takes this computer's launcher out of the list. `Sdk.vm` names
  the game VM, declared only while the settings run the game in a VM on Windows or a Mac (a conditional
  parameter). The run properties `botmaker.launch.target` and `botmaker.session.vm` are no longer written;
  `-D` still wins for a bot started by hand. A machine's old run property, still in Studio's settings, wins too
  until the first pick in 🎮 Game or ⚙ Bot Settings, which clears it.

- **A flow can run another flow as one card.** `Flow.subflow(DAILY)` is a card that walks `DAILY` to its end,
  under `DAILY`'s own limits and switches; `Flow.edge(Activities.Collect.NOTHING_LEFT, DAILY)` wires into it and
  `Flow.edge(DAILY, Activities.Claim.DONE, Activities.Rest.class)` out of it, on the outcome `DAILY` ended on.
  Declare the inner flow above the one that runs it: a run refuses one read before its declaration. The trace
  says when a sub-flow starts and ends, and the runner's skip list reaches activities inside sub-flows. A
  `Flow.Step` now holds a card (`node()`; `activity()` still answers for an activity) and a `Flow.Edge` the
  sub-flow it leaves (`via()`). Studio reads and writes every one of these spellings, a reference to a flow
  (`Flows.DAILY`) kept by its name even while that flow is empty or equal to another. In 🔀 Activity Flow,
  *Add sub-flow* puts a card `▸ DAILY` on the canvas, offering only flows that don't run the one drawn, and moves
  `DAILY`'s declaration above it when it is below. The card's ports are the outcomes `DAILY` can end on
  (`Claim · Done`), read as the canvas opens; a wire on one `DAILY` no longer ends on is drawn broken, and an
  exit nothing wires is warned about. Double-click the card to open `DAILY`; the breadcrumb (`MAIN ▸ DAILY`)
  goes back. The flow picker and Flow menu became a flow tree on the left, each flow with its cards and a
  sub-flow card with its flow's, its menu adding, copying, renaming and deleting flows; a flow another one runs
  isn't deleted. The bot's `flow` parameter is picked from the same tree, read-only. A sub-flow card's label
  is `▸ DAILY` in the trace too. Claude does the same through the assistant: `add_subflow` adds a card (moving
  the inner flow above, refusing one that would loop), `connect` and `disconnect` take `fromFlow` to wire a
  card's exit, a card is named by its flow wherever a tool takes one, and `read_flow` lists each card with its
  exits, the broken ones apart, and which flows run each flow.
- **`Sdk.flow()` is gone, and so are presets.** The flow moved to `Flows.MAIN` and its `.home(…)` to
  `Sdk.run()`; `Flow.of` takes four parts (no preset list), and `FlowLayout.of` keys its cards by flow
  (`FlowLayout.cards(…)`). A preset is now a flow of its own. Nothing converts a 1.4.2 bot's values: Studio's
  upgrade repairs them like the rest of its code, so a value whose id is gone is removed (kept, unmarked, while
  the bot still names it) and one that no longer compiles takes its first value, marked `@Refactor`. The flow
  is drawn again.
- **`Points` and `Regions` became `Spots` and `Zones`.** On upgrade the old classes are removed, or kept
  unmarked while the bot names them; each spot and area is saved again (`save_point`, `save_region`).
- **No `<name>.json` beside a picture.** The resolution sidecar is neither written nor read: a picture with no
  `.in(Size)` is taken to be cut at the bot's screen size, and one in a bot that names none is matched as it is.
  `TemplateLibrary.saveTemplate`/`replaceImage` lost their size arguments; an exported picture set carries no
  sidecars.
- **An activity is its outcome enum.** `Activities.java` is a class of enums, one per activity, whose constants
  are its outcomes: `public enum Collect implements Outcome { NEXT, NOTHING_LEFT }`. `Outcomes.java`, the
  `Activity` interface you implemented, `Outcome.NEXT`, `Outcome.DISABLED` and `Step.reports(…)` are gone;
  `NEXT` is an ordinary constant Studio puts in each new activity.
- **A body returns its own activity's enum** — `public static Activities.Collect body()` — and
  `Flow.activity(Activities.Collect.class, Collect::body)` ties the two, so a body reporting another activity's
  outcome does not compile. `ActivityBody<O>`; a card not written yet is `ActivityBody.none()`.
- A wire is `Flow.edge(Activities.Collect.NOTHING_LEFT, Activities.Battle.class)`: it leaves the outcome's own
  activity. Where a switched-off activity goes is the step's `.whenOff(Activities.Collect.class)`.
- The start, a preset and `ActivitySwitch.enable/disable/active` name an activity by its class literal.
- **`Bot.runFlow(Sdk.class)` replaces `Bot.run(goHome, Sdk.class)`**, and what gets the game home is the flow's
  `.home(Gamebot::goHome)`. `runFlow` is in the insert menu, inside `main` only, as "Run activity flow".
- A run ends on an outcome nothing is wired to, or a body returning `null`, and says which.

### Changed

- **Auto-arrange and Recenter show every card and wire.** A wire that skips columns passes between their cards,
  a wire back to an earlier activity (or onto its own card) goes around the cards instead of through them, and
  wires meeting at one card arrive a few pixels apart. Cards follow the order of the ports wired to them, so
  fewer wires cross. The canvas grows to hold a long flow, and Recenter zooms out until everything fits; a flow
  too big even then is centred on its start card.
- **The flow parameter picks a flow by its name.** `Sdk.flow`'s list writes the flow picked (`Flows.EZF`), even
  when it is still empty or a fresh duplicate equal to another. `Flow.NONE` shows as *(no flow)*, and a bot with
  a single flow and none picked is prompted *Run EZF*.
- **The Activity Flow window no longer says "reopen the project"** when it has nowhere to save. Studio now adds
  the missing `run()` itself. What is left is said: the project is open read-only, or its `Sdk` class is
  outside `plugins/sdk/`.
- **"Runs" is a list, not a text field.** An activity's side panel lists the methods returning its enum, and
  *Create method…* writes one (`Collect::body`, returning the enum's first outcome) and picks it. With no card
  selected, **Home** picks the flow's way home the same way, among the bot's `public static void` methods.
- **NEXT is no longer a fixed port.** On the Activity Flow canvas and in *New activity*, NEXT is an ordinary
  outcome: rename it or remove it once the activity has another. An activity keeps one outcome at least, for
  its body to return.
- The `return` picker lists the outcomes of the enum the method returns, whether or not the flow links that
  method yet; the activity picker lists every enum in `Activities.java`, drawn or not.
- A fresh `Outcome` is written `Outcome.NONE`, which ends a run like `null`.
- An activity named in capitals (`XPFarm`) keeps its name through a save, and card positions are kept by the
  enum's name.

No source changes since v1.4.1; re-released for updated upstream pins. The JitPack build now survives the
builders that refuse the `statx` syscall, which lost v1.4.0.

No source changes since v1.4.0, which never built on JitPack: it landed on a broken builder, and a tag that
built `Error` stays broken. This is v1.4.0 as it was meant to resolve; read v1.4.0's notes below.

### Build

- The JitPack build deletes each downloaded archive once unpacked, skips the JDK's sources, and prints disk
  space, Maven's launcher jar and the JDK version before building.

## [1.4.2] — 2026-10-10

No source changes since v1.4.1; re-released for updated upstream pins. The JitPack build now survives the
builders that refuse the `statx` syscall, which lost v1.4.0.

No source changes since v1.4.0, which never built on JitPack: it landed on a broken builder, and a tag that
built `Error` stays broken. This is v1.4.0 as it was meant to resolve; read v1.4.0's notes below.

### Build

- The JitPack build deletes each downloaded archive once unpacked, skips the JDK's sources, and prints disk
  space, Maven's launcher jar and the JDK version before building.

## [1.4.1] — 2026-10-10

No source changes since v1.4.0, which never built on JitPack: it landed on a broken builder, and a tag that
built `Error` stays broken. This is v1.4.0 as it was meant to resolve; read v1.4.0's notes below.

### Build

- The JitPack build deletes each downloaded archive once unpacked, skips the JDK's sources, and prints disk
  space, Maven's launcher jar and the JDK version before building.

## [1.4.0] — 2026-10-10

### Build

- JitPack builds with a Temurin 25 and a Maven 3.9.9 the build downloads itself, not the builder's: some
  builders fail their JDK download or ship a Maven that cannot start.

### Added

- **Set up a Linux game VM.** *Set up a game VM…* starts with *1. System*:
  - **Windows**, for 3D and DirectX games, one at a time;
  - **Linux**, for several games and bots at once, each on its own screen, with 2D games. It runs on QEMU, and
    Ubuntu downloads itself, so there is no disc to pick.

  Bot Settings names each VM's system. A bot in a Linux VM gets a screen of its own there, so several bots
  share one VM; `window("…")` and `desktop()` are that screen's. Its VM screen opens a screen of its own too,
  where *Start Steam here* starts Steam to sign in, and *Sign in to Epic…* signs Legendary in (Epic's page
  opens in your browser; paste back the code it shows). *Copy a game from this PC* copies a Steam or Epic game
  into a Linux VM too.
- **A game's life in a game VM.**
  - `Target.isRunning()` asks the guest whether the game runs. Before, it reported only that the VM was open,
    and it still does when the guest can't tell (a `cli:` target).
  - A recovery's `Target.restart()` ends the game's processes in the guest, then starts it again. Before, it
    asked a running game to start once more.
  - Opening the VM no longer starts a second copy of a game the last run left running there (the session's
    `launch` checks).
- **A window inside the game VM as the capture source.** While the bot runs in a VM, `window("…")` finds the
  window among the guest's own windows, and `desktop()` is the guest's whole screen. The bot captures and
  clicks there in the guest's pixels, so several windows in one VM are each a source. The same holds in a
  private display: `Window.find`/`all`/`foreground` ask the bot's session, as `Mouse` already did, and
  `desktop()` reads the session's screen. 🎯 Capture Source gains a *Game VM* section when the bot's VM is
  named on this computer: *Whole VM screen*, then one tile per guest window with its thumbnail, read from the
  running VM. Live on `vmw`: `window("Notepad")` found and captured the guest's Notepad.
- **Copy a game from this PC into the game VM.** The VM screen's *Copy a game from this PC* lists this PC's
  Steam and Epic games; the one chosen is copied into the VM (QEMU or VMware), with its progress, and recorded in the
  VM's launcher, which then checks its files instead of downloading it.
- **Run the game in a virtual machine, on Windows.** `BotSettings.Where.VM` (`vm`): the bot runs the game
  in a game VM that Studio set up, and drives it while the user keeps their computer. The VM is the
  `botmaker.session.vm` run property, or the only one set up on this computer. A VM that can't be opened
  stops the run and says why; it doesn't fall back to the desktop. Where the game runs now resolves to a place
  (`SessionBootstrap.where()`), and a place this computer doesn't have puts the game on the desktop: a private
  display on Windows, a VM on Linux. `Session.enable()` means a private display on Linux, and the settings'
  VM on Windows when they name one. A target a Windows guest can't start (Heroic, an emulator app) stops the
  run before the VM boots.
  - **⚙ Bot Settings on Windows:** *Run the game in: My desktop / A virtual machine*. The VM row lists the
    game VMs on this computer (one still setting up says so), with *Open VM screen*, and *Set up a game VM…*.
    The take-over tick is the desktop's alone.
  - **Set up a game VM…:** finds VMware Workstation or QEMU, installs QEMU (one administrator prompt) and
    turns the Windows Hypervisor Platform on. It links Microsoft's Windows 11 page and takes the `.iso`, sizes
    the VM from this computer, then installs Windows by itself (20–40 minutes), one sentence per step with the
    guest's screen. It opens beside the editor and outlives Bot Settings; closing it stops following, and *Go
    on setting … up* resumes. *Run this bot's game in it* writes `Where.VM` and the VM's name.
  - **Open VM screen:** the VM's screen in a Studio window, with your mouse and keyboard going to it, to
    install the game and sign in to Steam. It starts the VM if it's off; closing it leaves the VM running.
    Its bar shows the VM's store launchers, ✓ or *Install Steam* / *Install Epic Games Launcher*, which
    installs it in the VM silently.
  - **Shut down VM**, in Bot Settings' VM row and on the VM screen: Windows shuts down as for its power
    button, and is powered off if it hasn't finished within three minutes. Bot Settings says whether the VM
    runs, and keeps two settings of the VM's own, both off: *Shut it down when Studio closes*, and *when
    nothing has used it for* some minutes (a bot running in it, or its screen open; QEMU only).
  - **▶ Launch game** starts the game in the VM. A run's recovery restarts it there, and asks the VM, not this
    computer, whether it runs. A VM shut down while a bot runs ends the run, saying so, rather than being
    started again.
  - The 5 `SessionBootstrapTest` cases about a private display run on Linux only.

- **🎮 Game: the game this bot plays, on the toolbar.** The button shows the current game's name and cover.
  It opens the game dialog, which Project Setup's launch row now opens too. The dialog shows:
  - a grid of small covers (Steam's portrait art, an Epic game's own icon), and above it a row of radio
    buttons that picks what the grid shows: **All** (every game, each once), **Recent** picks, then one per
    launcher on this computer — Steam (without Proton and the runtimes), Epic, Heroic (an Epic game once),
    Faugus, Lutris, GOG on Windows;
  - then the Android apps Waydroid put in the menu, with the emulator picker for any other emulator or a
    phone; the menu's own games; and every other app, which All leaves out;
  - a search box, **▶ Launch game** (starts it, honouring *Run the game in*, without running the bot), and a
    row to type a target.

  A pick is kept on this computer only, as before. The recent picks are the run property
  `botmaker.launch.recent`.
- **Add a Windows program…** (Linux): pick an `.exe`, and it is added to Faugus Launcher with Faugus's default
  prefix and runner and becomes the target. Without Faugus, the dialog offers to install it from Flathub.
- **Two new launch targets:** `lutris:<id>`, a Lutris game, and `desktop:<id>`, any app in the desktop's menu.
  The game dialog replaces Project Setup's flat grid (`LaunchTargetChooser`, deleted).
- **The overlay editor knows your bot.** In a Studio with the new overlay editor:
  - each activity's body is a chip to edit;
  - the panel opens over the window `Sdk.captureSource()` names, and ⇄ Change opens 🎯 Capture Source;
  - what the panel checks, cuts and shows Claude is that capture source's own frame — a bot narrowed to a
    region is checked in that region — not Studio's grab of the whole window. An emulator is still grabbed
    by Studio, as its window: grabbing it here would connect adb or start it;
  - a picture call says live whether its picture is on screen and where. For a click, it says where the click
    would land, and nothing clicks;
  - its Picture, Point and Flow tabs cut a picture straight into `Pictures`, insert a click at a point, and
    open 🔀 Activity Flow.
- **Claude can see and shape your bot from Studio.** The SDK offers it these tools:
  - **seeing:** `screenshot` (a part of it, shrunk, or with a labelled grid), `find_picture`, `which_screen`
    (every picture scored on one frame), `wait_for_picture`, `read_text`, `find_text`, `pixel_color` and
    `find_color`;
  - **pictures and places:** `list_pictures`, `crop_picture`, `show_picture`, `rename_picture`,
    `delete_picture` (refused while in use, unless its uses move to another picture), `replace_picture`,
    `save_point` and `save_region`;
  - **the flow:** `read_flow`, `add_activity`, `rename_activity`, `remove_activity`, `connect`, `disconnect`
    and `set_start`;
  - **where it looks and how it runs:** `get_capture_source`, `set_capture_source`, `list_windows`,
    `get_settings`, `set_setting`, `list_emulators`, `use_emulator`, `get_launch_target` and
    `set_launch_target` (this computer's launch target: a Steam, Epic, Heroic or Faugus game or an emulator app,
    by a plain id — never a command line or an executable, which only you set).

  Each one writes through the same path as the SDK's own windows. None clicks, types or starts anything.
- **Named spots and areas.** A bot can keep `Points` (`Points.CLAIM = new Point(412, 230)`, for
  `Mouse.click`) and `Regions` (`Regions.BAG = new Rect(…)`, for `.region(…)`) constants, as it keeps
  `Pictures`. Studio writes the two empty classes beside `Pictures.java`; Claude's `save_point` and
  `save_region` fill them.
- **▶ Try one statement.** `Bot.trial(body, Sdk.class)` installs your values as `Bot.run` does and runs only
  `body`, with no launch and no recovery. Studio calls it; a bot does not. `ImageFinder.bestMatch` answers the
  best place a picture sits at any score, for the overlay's probe. It is hidden from the palette.

- **Watch your bot over the desktop while it runs.** In a Studio with the run overlay, the bar names the
  activity your bot is in and what it just did there ("Collect · clicked · line 42"). The desktop gets a green
  box where it found a picture, with its confidence, and a dot where it clicked; each fades after a second
  and a half, and neither takes your clicks or the bot's. Boxes and dots are drawn for a bot that drives your
  own desktop only; one that drives an emulator or a private display still gets its line in the bar. Nothing
  changes in your bot's code.
- **A game that isn't on any emulator yet can be found and installed from the game dialog (🎮).** Type its
  name in the search field and press *Search Google Play for "…"*: the results come from Google Play, searched
  from your computer, so no emulator has to run. *Install on…* lists your emulators and phones, says where the
  game already is, and can create a new LDPlayer, MEmu or MuMu instance (BlueStacks and GameLoop open their own
  manager). The instance is started if needed, the game's Google Play page opens in it, and you press Install
  there. *Install from file…* does the same with an `.apk`, `.xapk` or `.apks` file. Either way the game
  becomes what this computer launches.
- **A phone connects over Wi-Fi without typing an address.** In *Connect a phone*, *Pair with QR code* shows
  a code to scan from the phone's *Wireless debugging ▸ Pair device with QR code* (Android 11+); the phone pairs
  and connects, and appears in the list. A phone paired before, with Wireless debugging on, is listed under
  the adb server's phones with a *Connect* button. Typing the pairing code and addresses still works.

### Changed — breaking

- **Activities and outcomes are enums, and a label is the constant's name.** A bot's `Activities.java` is
  `@SdkValue(SdkValue.Id.ACTIVITIES) public enum Activities implements Activity { COLLECT, BATTLE }`, and its
  `Outcomes.java` is the same for `Outcome`. `Activity` and `Outcome` are interfaces now. `label()` is the
  constant's name as words: `NOTHING_LEFT` is "Nothing left". `Outcome.NEXT`, `Outcome.DISABLED` and
  `Activity.NONE` stay. `Activity.named` and `Outcome.named` are deleted, so rewrite each
  `static final Outcome X = Outcome.named("…")` as the constant `X`. The Activity Flow keeps a typed label as
  its constant's words, so "bag full" becomes `BAG_FULL`, shown as "Bag full". A refused add now stops a save
  instead of writing the value spelled out. So does a flow naming a constant the enum lacks: one written by hand
  in another case (`bagFull`) is shown, but no card can name it back. `Activity` and `Outcome` share `label()`
  through `api.flow.Labelled`. An outcome box in a body's return slot refuses a label that no
  constant holds; *+ New outcome…* makes the constant. The run's trace prints an outcome's label.
- **`@SdkValue` marks the SDK's values in a bot, instead of `@Managed("…")`.** `Sdk.java`'s methods are
  `@SdkValue(SdkValue.Id.FLOW)`, `FLOW_LAYOUT`, `CAPTURE` and `SETTINGS`, and the `Pictures`, `Activities`,
  `Outcomes`, `Points` and `Regions` classes `@SdkValue(SdkValue.Id.PICTURES)` and so on
  (`com.botmaker.sdk.api.bot.SdkValue`). A misspelt one is a compile error. The contract dropped `@Managed`, so a
  bot written for an earlier SDK changes each `@Managed("flow")` to `@SdkValue(SdkValue.Id.FLOW)` and its
  import to `com.botmaker.sdk.api.bot.SdkValue`.
- **A flow step and the bot's settings are written as named links.** A step is
  `Flow.activity(Activities.COLLECT, Collect::body)` followed by `.described("…")`, `.off()`, `.goesHome()`,
  `.checksPopups()` and `.reports(List.of(…))`, each only when it is not the default; the bot's settings are
  `BotSettings.defaults()` followed by `.foundDelay(…)`, `.notFoundDelay(…)`, `.centredClicks()`,
  `.confidence(…)`, `.compareMargin(…)`, `.where(…)`, `.takesOver()`, `.displayBackend(…)`,
  `.inputBackend(…)`, `.maxRetryAttempts(…)` and `.debugOff()`. The seven-argument `Flow.activity`,
  `BotSettings.of`, `BotSettings.clicks`, `BotSettings.vision` and `BotSettings.runIn` are gone: a bot written
  for an earlier SDK rewrites each step and its `settings()` this way. `.debugOff()` is deprecated with the
  `debug` setting it writes.
- Internal, for plugin code that reached into the session module: the session a bot drives is now held by
  `internal.session.BotSession` (was the session module's `ActiveSession`), sessions come from the session
  module's `Sessions`, and its backend type is `SessionBackend` (was `NestedSession.Backend`). No bot code
  changes.
- **One "Run the game in" setting.** ⚙ Bot Settings used to have four overlapping settings: *Drive the real
  mouse and keyboard*, its Linux backend, *Run in a private display* and its display backend. It now asks one
  question: *A private display* (the default) or *My desktop*. *Take over the mouse and keyboard* shows only
  for My desktop, with a hint that some games ignore the events sent to their window. The two backends are
  under *Advanced*. On Windows the window shows the take-over tick only.
  - In the bot's Java, `BotSettings.input(…)` and `BotSettings.session(…)` are replaced by
    `BotSettings.runIn(Where, takeOver, DisplayBackend, InputBackend)`. `BotSettings.of` takes four parts
    plus `debug`, `realInput()` is `takeOver()`, and the enums' `label()` is `displayName()`. A bot's
    `Sdk.settings()` written with the old calls no longer compiles, and ⚙ Bot Settings can't read it. Replace
    the two calls by hand: `input(real, inputBackend), session(isolated, displayBackend)` becomes
    `runIn(isolated ? Where.PRIVATE_DISPLAY : Where.MY_DESKTOP, real, displayBackend, inputBackend)`.
  - The run property is `botmaker.session.where=private-display|my-desktop` (`BOTMAKER_SESSION_WHERE`). It
    replaces `botmaker.session.isolated`.

### Fixed

- The emulator picker lists LDPlayer, MEmu, MuMu and MSI App Player instances on Windows, not only
  BlueStacks, under the names those products show. Below the list, an installed product with no instance says
  so, and why when it can (GameLoop before its Android engine is downloaded).
- The game dialog (🎮) lists each emulator's apps as cards, one radio per instance ("MuMu Player: Android
  Device"), under the names the apps show and with their icons — the ones last seen on it, so a stopped
  instance's apps are there too, dimmed: picking one starts the instance first. Opening the dialog asks each
  running instance for its apps again. The emulator picker's apps have names instead of package names, and off
  Linux the Waydroid radio is "Other emulator or phone".
- An emulator row says running, starting or stopped as its product reports it. A stopped one whose port another
  emulator holds says which ("port 5555 is in use by BlueStacks: …") and lists no apps from it; one that is up
  with ADB turned off says where to turn it on. A bot's `running()` check and launch wait use the same answer, so
  a bot no longer drives BlueStacks when it asked for LDPlayer. Long instance names no longer cut off the brand
  and the state.
- A bot on a private display no longer takes over your desktop's mouse and keyboard. A ticked real-input
  setting escalated the desktop's input whatever the session.
- A missing gamescope or Xephyr stops the run with the command that installs it. The run used to put the game
  on your desktop and only say so in the log. ⚙ Bot Settings, ▶ Launch now and the Remote Pilot offer the
  install, through your system's password prompt.
- ▶ Launch now and the Remote Pilot use the display backend your settings pin. The Pilot's own backend choice
  is gone. The *Automatic* label says what it does: gamescope, and Xephyr for emulator apps.
- On a scaled screen, the Remote Pilot's desktop frame and the screen chooser's crop are in device pixels, the
  pixels a tap lands in. The Pilot grabbed at the logical size, and the chooser scaled a second monitor's
  offset by its own scale, so on mixed scales it cropped the wrong part.
- On Windows, with "Take over the mouse and keyboard" off, every mouse and key gesture now goes to the game window
  in the background, not just left clicks. A run warns when its first three clicks change nothing in the game,
  which means the game needs the setting on. Clicks on a windowed game no longer land a title bar's height too
  high, and they line up on a scaled screen. ⚙ Bot Settings says so under the checkbox.

### Changed

- The pom carries a real version and names its upstreams' versions, so a tag's pom says what it was built
  against; `.deps.env` is gone and JitPack runs a plain `mvn install` (umbrella
  `docs/refactor/43-real-versions.md`). A local build installs as `1.3.1-SNAPSHOT` and so on, no longer
  `0.0.0-SNAPSHOT`: a bot pinned to `0.0.0-SNAPSHOT` keeps the last such jar until its pin moves.
- Published as `com.github.BotMakerDev:botmaker-sdk` (was `com.github.LiQiyeDev`), and resolves shared,
  session, the contract, the toolkit and basics under the new groupId. A bot's pom names it as
  `com.github.BotMakerDev:botmaker-sdk`; tags already built under the old groupId still resolve under it.

- **The Remote Pilot's pause is Studio's pause** when Studio can pause a run, so pausing from the phone and
  from the run overlay is one pause. Under an older Studio the pilot pauses the bot itself, as before.

**Needs a Studio whose contract has the run overlay.** An older Studio refuses this SDK's plugin by name, in
Manage Plugins; your bot still builds and runs.

## [1.3.0] — 2026-10-05

### Changed — breaking

- **Activities and outcomes are constants of your bot, not strings.** Your project gets two classes beside
  `Sdk.java`: `Activities` (`public static final Activity COLLECT = Activity.named("Collect");`) and
  `Outcomes` (`public static final Outcome WON = Outcome.named("Won");`). A body returns `Outcomes.WON` or
  `Outcome.NEXT`, and the flow's steps, arrows, presets and start name the same constants. A misspelled
  outcome is now a compile error instead of a run that silently ends, and renaming an activity or outcome in
  the Activity Flow renames every use of it.
- `Activities.outcome("…")` and `Activities.next()` are gone: return the `Outcomes` constant, or
  `Outcome.NEXT`. `Outcome.of` is now `Outcome.named`.
- `Activities.enable/disable/active` are now `ActivitySwitch.enable/disable/active`, and take an `Activity`
  constant rather than a name.
- In `Sdk.flow()`, `Flow.activity(...)` takes the activity first (`Flow.activity(Activities.COLLECT,
  Collect::body, …)`), and `Flow.edge`, `Flow.preset` and the start take constants.

### Added

- Activity and outcome names are free text in the Activity Flow ("Bag full"); each becomes a constant
  (`Outcomes.BAG_FULL`) that the window adds, renames and removes for you. A constant your code still uses is
  kept, and the window says where it is used.
- An outcome is one constant: renaming it on one activity renames it on every activity that reports it.
- The outcome picker in a `return` ends with **+ New outcome…**, which makes the constant and adds it to that
  activity's outcomes.

### Changed

- **The plugin's windows follow your theme.** Remote Pilot, Project Setup, Bot Settings, the capture-source
  picker and the emulator dialogs drop their hard-coded greys, oranges and greens for the theme's text roles,
  so they read in the dark themes too. Overlays drawn over a live game keep their own dark look.
- **The plugin's windows reopen at the size you left them.** The Activity Flow, Resource Manager, Tags,
  picture picker, New activity, Project Setup, Bot Settings and capture-source windows are built by the
  toolkit's `Modals.window`, and come back at the size they last closed at in the session.
- **Background checks report their failures.** The emulator, phone, Remote Pilot, launch, text-reading and
  picture-matching windows do their slow work through the toolkit's `Async`; a launch or a Remote Pilot start
  that fails says why, as before, and a failed object-capture solve no longer leaves its spinner turning.
- **Nothing changes for a bot.** The plugin half declares `Pictures`, `Activities` and `Outcomes` as open sets
  of `ImageTemplate`, `Activity` and `Outcome` (the plugin contract's typed open sets), and changes them through
  the toolkit's `ManagedSet`, so a constant of the wrong kind cannot be added to one.

## [1.2.3] — 2026-10-01

### Fixed

- **1.2.2 never reached JitPack: this release is the one to install.** The build command lost a space
  (`-B-Dbotmaker.shared.version=…`), Maven refused it, and `com.github.LiQiyeDev:botmaker-sdk:v1.2.2` has no
  artifacts. Nothing in the library changed.

## [1.2.2] — 2026-10-01

### Added

- **`Chance`, random numbers for a bot** (`com.botmaker.sdk.api.random`): `between(min, max)` (a whole number,
  both ends included), `chance(probability)` (a coin flip weighted by `probability`), `pick(options…)` (one of
  some text) and `duration(min, max)` (a random length of time). There was no random in the SDK at all. A
  random pause stays `Wait.between(min, max)`.
- **`Ask`, a question for the person running the bot** (`com.botmaker.sdk.api.console`): `text`, `number`,
  `whole`, `yesNo` and `choice(prompt, options…)`. Under Studio it is a dialog sent over the run's telemetry
  channel; anywhere else the prompt is printed and the answer read from the console. An answer that does not
  read is asked again; a cancel throws `CancellationException`. Needs a Studio and `botmaker-shared` from the
  same release.

### Removed

- **`BotMaker`** (`print`, `readLine`, `readInt`, `readDouble`, `readBoolean`) and the `BM-INPUT` marker its
  reads printed on stdout: a question is `Ask`, and printing is `System.out.println`.
- **Plumbing a bot never writes left `api` for `internal`**: `Game`, `Target`, `LaunchTarget`, `Emulator`,
  `Emulators`, `EmulatorRef`, `EmulatorSource`, `Session`, `Watchdog`, `BotStuckException`, `Flows`, `Window`.
- **`Direction`**, which no call took, with its arrow-pad editor.
- **`Bot.start(…)`** (both forms) and **`StartMode`**: `Bot.run` is the entry point.
- **The launch annotations** (`@SteamAppId`, `@EpicAppName`, `@HeroicAppName`, `@FaugusGameId`,
  `@ProgramPath`, `@LaunchOption`) and their game-grid editors: nothing offered carried them.
- **Second spellings of the vision calls.** Each operation keeps two shapes, plain and `CaptureSource`
  (Studio's upgrade repairs a bot):
  - every per-call `double confidence` and compare `margin` overload of `ImageFinder`, `ImageClicker` and
    `ImageWaiter` — both are `BotSettings`' (`BotSettings.use(…)` to change them for a while);
  - `ImageClicker.click(template, source, confidence, delayMs)` — the pause is `BotSettings`' `foundDelay`;
  - `findAny`/`clickAny` over `ImageTemplate...` — pass an `ImageTemplateGroup`;
  - the whole-seconds `int` timeouts of `ImageWaiter` and the `long` milliseconds ones of `Pixel` and
    `Text` — a timeout is a `Duration`;
  - `Pixel.colorAt(x, y…)` and `matchesAt(x, y, …)` — take a `Point`; `Pixel.find(color)`,
    `find(color, source)` and `findInRange(low, high)`, which defaulted the `Precision` — pass one.
- **`@Setting`**, the annotation on `BotSettings`' setters that told Studio how to draw them. No bot wrote it;
  the ⚙ Bot Settings sliders read the same labels and ranges from the SDK plugin now.
- **`ImageTemplate`'s threshold** (`threshold()`, `setThreshold`, the two-argument constructor): no matcher
  read it and nothing set it; how sure a match must be is `BotSettings`' confidence.

### Changed

- **The packages are named by what a bot does** (imports move; Studio's upgrade repairs a bot):
  `api.interaction` is `api.input` (`Mouse`, `MouseButton`, `Keyboard`, `Key`, `Combo`, `KeySequence`);
  `Wait` and `Time` are `api.time`; `Debug` and `BotMaker` are `api.console` (was `api.util`); OCR —
  `Text`, `TextMatch`, `TextResult`, `OcrOptions`, `OcrLanguage` — is `api.text`; `ActivityBody` is
  `api.flow`.
- **The last text match is `Text.lastMatch()`** (and `lastMatchList`, `lastMatchFound`, `clearLastMatch`,
  `ifLastMatch`), no longer `Vision.lastTextMatch()` and its family.
- **An emulator source is `CaptureSource.emulator("name")`.**
- **`api.*` breaks freely**: the never-delete rule and its japicmp gate are retired.
- **The palette offers the calls a bot makes and nothing else.** Thirty-seven value and plumbing types lost
  `@Palette` + `@Hidden` (contract 0.4.0: `@Palette` means offered). The value types — `Point`,
  `MatchResult`, `ImageTemplate`, `Key` and the rest — are still recognised because an offered call takes or
  returns them; `Debug`, `Watchdog`, `Session`, `PopupGuard`, `Flows` and `BotMaker` no longer appear in
  Studio at all. Offered classes are listed alphabetically.
- **An activity body takes no argument**: `public static Outcome body()`, returning
  `Activities.outcome("BAG_FULL")` or `Activities.next()`. The flow knows which activity is running, so an
  undeclared outcome is still reported on the console, and Studio's outcome picker now lists only the
  outcomes of the activity whose body the call sits in (every outcome elsewhere). `ActivityBody.run()` has no
  parameter.
- **`Emulators`, `Game` and `Target` are no longer in the palette**: the run connects and launches the
  project's target itself. They stay public for a hand-written bot.
- **`Time` is ten members**: `now`, `today`, `currentTime`, `hour`, `minute`, `dayOfWeek`, `isBetween`,
  `isDay`, `isMonth`, `format`. It reads the machine's own zone.
- **Studio traces every call your bot makes into the SDK**, so `Mouse`, `Wait` and `Keyboard` no longer print
  a line of their own for each call. Run from Studio, the trace reads `[Mouse] click(…)  3 ms`.
- **A debug line is named after the class that wrote it, and only that**: `[ImageFinder]`, not `[Vision]`;
  `[PopupGuard]`, not `[Popup]`.
- **Errors show with debugging off.** `Debug.error` prints and traces whatever the debug switch says, an
  activity that throws logs its name and stack before the bot recovers, and a thread that dies of an
  uncaught exception says so. The run connects to Studio's trace as it starts, not at its first vision call.
- **A collapsed run's count is shown once**: `ore not found over 3.4s (×47)`, not `×47` in the text and again
  as the count.
- `Bot.run` and both `Bot.start` are `@Untraced`: they hold the whole run.

### Removed

Deleted outright rather than deprecated — nothing used them.

- `ActivityContext` (use `Activities.outcome`/`next`/`enable`/`disable`).
- `@TraceSource`: a line is traced under its class's own name, which the Trace tab filters by.
- `Images` (a picture named by a string; the `@Managed` `Pictures` constants replace it).
- `Emulator.platform()`, `EmulatorRef.platform()` and `Window.targetWindow()`, which named botmaker-shared
  types a bot cannot write down. `Window.capture()` stays for the vision layer and is `@Hidden`.
- `Time`: `second`, `millisecond`, `dayOfMonth`, `month`, `year`, `nowUtc`, `hourUtc`, `minuteUtc`,
  `secondUtc`, `millisecondUtc`, `now(ZoneId)`, `now(String)`, `getDefaultTimeZone`, both
  `setDefaultTimeZone`, `formatUtc`, `elapsedMillis`, `elapsedSeconds`, `isBetweenUtc`, `currentTimeMillis`,
  `nanoTime`.

## [1.2.1] — 2026-09-29

### Added

- **The Remote Pilot takes keys and text.** `{"cmd":"input","kind":"key","key":"ENTER"}` presses an `api.interaction.Key`
  by name and `{"kind":"text","text":…}` types (control characters dropped, 256 at most), on the route the last
  frame came from: a nested session's controller, an emulator's `input keyevent`/`input text`, or the host
  `:0`. **On `:0` a key is sent only while the focused window is the streamed frame** (each edge within
  16 px), since a key cannot be clamped to the frame the way a tap is and the pilot may be reachable over
  Funnel; otherwise the phone gets `{"type":"notice","text":…}` saying to tap the window first. On connect the
  server announces `{"type":"input","kinds":[…]}` so a phone shows its keyboard only when the host takes keys.
  Both new messages are in the shared wire corpus (`pilot-wire/wire-golden.json`, digest moved in both repos).
- **The bundled BotPilot client** (`src/main/resources/pilot/`) is rebuilt with pinch-zoom and the keyboard.

### Changed

- **An input of a kind this SDK does not know is logged** (`Pilot: ignoring input of unknown kind "…"`) and
  still ignored, where it was dropped without a word.

## [1.2.0] — 2026-09-29

### Added

- **The Remote Pilot says why a phone cannot connect, on both ends.** Over Tailscale, the pairing dialog shows
  each phone on the tailnet and whether Tailscale sees it online (`○ Pixel 10 — offline in Tailscale, last seen
  9 days ago`), with what to do on the phone. On the phone, *Can't reach this connection* now lists the steps
  for the way it was paired: Tailscale (connect, Always-on VPN, battery Unrestricted), Funnel, a quick tunnel
  (its address changes, scan again) or the local network (same Wi-Fi).
- **The Remote Pilot's pairing dialog lets you pick how the phone reaches it**, from four free ways:
  Tailscale (the default), Tailscale Funnel, a **Cloudflare quick tunnel** (a public `trycloudflare.com`
  address with no account and nothing on the phone; it needs `cloudflared` installed, and the address changes
  each time the pilot starts) and the local network. The choice is remembered. When the one you picked cannot
  start, the pilot falls back to Tailscale or the local network and says why; it never falls back to a public
  address. Behind Funnel or a tunnel the server listens on this computer only, and the token is still
  required.

- **A run started from Studio sends its debug output to Studio as structured lines**: level, source (the
  `[Vision]`, `[Game]`… it starts with), how many times a repeated line happened, and where on screen. The
  console output is unchanged.
- **`-Dbotmaker.debug=true|false` on the run wins over the `debug` in your Bot Settings.** The setting still
  decides for a run that does not say.
- **`Debug.log` names the class that wrote the line.** `Debug.log("hello")` in `Collect` prints
  `[Collect] hello`, so you never write the prefix yourself. Put `@TraceSource("Farming")` on a class to show
  another name, or start a message with `[Name]` to name one line.

- **Heroic and Faugus games are picked from a grid.** `launchHeroic` and `launchFaugus` carry
  `@HeroicAppName` and `@FaugusGameId`, so their argument opens the launcher's installed games with cover art,
  as Steam's and Epic's do.
- **Project Setup ▸ Launch target ▸ Choose…** lists the games Steam, Epic, Heroic and Faugus already have on
  this computer and makes the pick what a run launches (a typed `kind:id` works too). Nothing about how to
  start the game is stored; its launcher knows. Background mode can then start a PC game in its own display.
- **Every toolbar button opens through its feature's own `open(ActionContext)`**, listed in the plugin's
  `SdkToolbarItems` with an id constant each. The buttons, their order and what they open are unchanged.
- **Parameter annotations saying what a `String` or a number is for**: `@SteamAppId`, `@EpicAppName`,
  `@ProgramPath`, `@LaunchOption` (`api.launch`), `@EmulatorName` (`api.emulator`), `@ActivityName`,
  `@OutcomeName` and `@Setting(label, …, min, max, step)` (`api.bot`), on the launch calls, the emulator
  calls, `Activities`, `ActivityContext.outcome` and the `BotSettings` withers. Nothing reads them while a bot
  runs; Studio picks each argument's editor by them. `launchSteam(int)` carries none: the game grid writes a
  `String`.
- **BREAKING: the bot's settings are its own Java.** `BotSettings` is a value now, declared in `Sdk.java` as
  `@Managed("settings") public static BotSettings settings()` —
  `BotSettings.of(BotSettings.clicks(500, 200, true), BotSettings.vision(0.8, 0.05), BotSettings.input(false,
  InputBackend.AUTO), BotSettings.session(true, DisplayBackend.AUTO), 20, true)`, or `BotSettings.DEFAULTS` —
  installed by `Bot.run` before the first click. **⚙ Bot Settings** on the toolbar edits it. The static
  setters (`setFoundDelay`, `setDefaultConfidence`, `useRealInput`, `enableDebugMode`, …) are gone: read
  `BotSettings.current()`, and change one for a while with
  `BotSettings.use(BotSettings.current().confidence(0.9))`. A project without the method runs on the defaults.
- **BREAKING: nothing reads `botmaker-project.properties`.** What a bot launches is a fact about this
  computer: the `botmaker.launch.target` system property, which Studio passes to every run and keeps out of
  the project. Debug output and the private display come from the settings above.
- **The Activity Flow's card positions are Java too.** `Sdk.java` gains `@Managed("flow.layout") public
  static FlowLayout flowLayout()`, returning `FlowLayout.of(Map.ofEntries(Map.entry("Collect",
  FlowLayout.at(80, 80)), …), true)`, and 🔀 Activity Flow rewrites it when a card moves or is renamed, so a
  clone opens on its author's canvas. A run ignores it. `flow-layout.json` is no longer written or read; a
  project without the method opens on an arranged canvas and says its positions are not kept.
- **A combo can be held.** `Combo.of(Key.CTRL, Key.S).held(Duration.ofMillis(200))` presses every key, waits
  200 ms, then releases them in reverse; a game that misses a press shorter than a frame now sees it. It reads
  `Ctrl+S (hold 200 ms)`, and the combination window has a *Hold* field in milliseconds with 0, 50, 200 and
  1000 presets. `Combo` gains a `hold` component; `new Combo(keys)` and `Combo.of(…)` still mean no hold.
- **`KeySequence` and `Keyboard.sequence`.** Combos one after another, each followed by a wait —
  `KeySequence.of(KeySequence.step(Combo.of(Key.CTRL, Key.A), Duration.ofMillis(100)), …)`, read as
  `Ctrl+A → 100 ms → Ctrl+C`. `Keyboard.sequence(sequence)` and `Keyboard.sequence(source, sequence)` press
  it, and both are in the palette. Its editor is a row per step (the combination, the wait after it, ✕),
  dragged by ⠿ to reorder, with *Add step*.
- **`Direction.CENTER`**: the match closest to the centre of the frame, the ⊙ in the middle of the direction
  pad. Added after every other constant, so none moves.
- **Every picture picker is the Resource Manager's gallery** (tags, search, large tiles) with *Capture new…*:
  the pictures a capture saves come back selected, ready to confirm. A picture row's ＋ picks several at once.
- **`ImageTemplateGroup` and `CaptureSource` draw themselves.** A group is the picture row; a source is a pill
  opening the capture-source tiles — *Project default* writes `Source.current()`, and a narrowed source reopens
  with its tile selected and its region filled in.

### Changed

- **Finding the bot's line for a trace or telemetry event walks only as far as it needs.** `IpcObserver` took
  a full `Thread.getStackTrace()` for every match, click and swipe while a host watched; it now asks shared's
  `Diag.Callers`, which stops at the bot's first frame, as `TraceSources` does. What is found is unchanged.
- **Without Tailscale, the Remote Pilot no longer listens on every network interface.** It bound `0.0.0.0`,
  which also put it on any VPN, container bridge or other network the computer was on. The local network
  choice binds the computer's Wi-Fi or Ethernet address only, and says who else can reach it.
- **The Remote Pilot shows the bot's log.** On the phone, **📜 Log** opens a drawer with the run's debug lines.
  It has a level floor and a search, and a phone that connects mid-run gets the last 200 lines. The served
  pilot client is rebuilt with it.
- **⚙ Bot Settings no longer shows "Print the bot's debug trace".** Studio's 🐞 Debug button decides debug
  output now, for every plugin and not only the SDK. The value stays in your bot's settings and still applies
  when the bot runs outside Studio. `BotSettings.debug()` is deprecated, with a note saying so.
- **Each debug line says which class and method wrote it**, so Studio's Trace tab can hide one class or one
  method's lines. A lambda counts as the method it is written in.
- **Key, combination, key-step and capture-source pills** label an unread value through the toolkit's
  `Slots.sourceOr`. `SdkScreenPicks` no longer implements a colour pick (the toolkit's `ScreenPicks.color`,
  which nothing called, is deleted); the colour editor's own sampling is unchanged.
- **`SdkPlugin` is one declaration** on the contract's `DeclaredPlugin`:
  `StudioPlugin.id(ID).named(NAME).types(…).parts(…).editors(…).values(…).recorded(…)`. Its `build…`
  overrides and the inline part list are gone; `SdkTypes.PARTS` holds the parts.
- **Types, parts and values are declared by the contract's steps, factories by method reference.** No method
  is named by string except `CaptureSource.region`, which javac cannot reference. The build is derived by
  invoking the factory, so the hand-written builds and their fallbacks are gone: a flow, a setting or a
  capture source whose argument is of the wrong kind is shown as written rather than defaulted.
  `POINT_TYPE`/`RECT_TYPE`/`SIZE_TYPE` are `POINT`/`RECT`/`SIZE`; the private `seeded` helper is
  `MATCH_RESULT`, `MATCHES`, `COLOR_MATCH`, `TEXT_MATCH` (`filledBy(Vision::lastMatch)`); `PictureAt` is a
  `RecordedValue.of(…).at(PictureAt::find)` constant; `SdkValues` uses `ManagedValue.method(…)` and names the
  pictures class through `TemplateNames.CLASS_NAME`.
- **The plugin's types are declared with the toolkit's `Types`.** `SdkTypes`' nested `…Type` classes are
  constants (`IMAGE_TEMPLATE`, `PRECISION`, `POINT_TYPE`, `COMBO`, …); `Point`, `Rect`, `Size` and
  `Precision` are `Types.record`, so their parts are the records' own. The copied `method`/`constructor`/
  `parts` helpers and the `Fixed`/`Shape`/`EnumType`/`SeededType`/`Wither` bases in `SdkTypes`, `FlowTypes`,
  `SettingsTypes` and `CaptureTypes` are deleted. `SdkPlugin` overrides the toolkit's `buildComponentTypes`/
  `buildManagedValues`, and every plugin window takes its owner from `Modals.owner`. No behaviour changes.
- **The keyboard picker fits its labels and knows your layout.** Numpad caps read "7", "+", "Enter" (the chip
  and tooltip still say "Num 7"), two-word caps take two lines, and a long label shrinks its font instead of
  being cut to "N…". **QWERTY / AZERTY / QWERTZ** above the board moves the letters to where your keyboard has
  them and is remembered; the cap labelled A still writes `Key.A`, which your system presses as its A.
- **A combination's keys can be reordered**: drag a chip to where it should be pressed; ✕ takes it out. The
  keypad's arrows (Num Lock off) are recorded as the arrows.
- **A point, size or rectangle's menu lists where to pick directly**: *Edit values…*, then the bot's source,
  another window or screen, and the whole desktop — no second menu after the first. *Edit values…* has
  steppers, a drawing to scale, a rectangle's right and bottom, and takes a pasted `x, y`.
- **Clicking a Precision frame answers.** A crosshair marks the pixel, its colour shows beside the frame as a
  swatch with RGB, hex and ΔE from the target (matches or not), and the blob it belongs to is outlined — in
  any mode, where a click outside a pin mode did nothing. Pins keep their size at any zoom.
- **A key combination takes any keys, in order.** Click or press keys and each is added — two ordinary keys,
  a modifier anywhere — shown as chips beneath the keyboard, each removable, with Clear. It held modifiers plus
  one key before, and opened empty on any other combo.
- **The drawn keyboard grows with its window**, so every cap shows in a small window and the board fills a
  large one; the keys with no place on a US board wrap onto rows of their own instead of one long row.
- **Every type implements `EditableType`** (contract 0.3.0): `ImageTemplate`, `ImageTemplateGroup`,
  `CaptureSource`, `Precision`, `Point`, `Rect`, `Size`, `Direction`, `Key`, `MouseButton`, `Combo`, and the four
  vision results. A result (`MatchResult`, `Matches`, `ColorMatch`, `TextMatch`) is a pill in plain words —
  *Last picture match*, *Pictures found*, *Last colour match*, *Last text read* — with its Java in the
  tooltip: the bot fills it in, so there is nothing to set.
- **Each `@Managed` value is declared once** (`internal.bot.SdkValues`: `FLOW`, `FLOW_LAYOUT`, `CAPTURE`,
  `SETTINGS`, `PICTURES`, typed `ManagedValue<T>` constants). The plugin lists them, `Bot.run` claims them
  through the contract's `ManagedValues`, and the windows read and write them through the toolkit's
  `ManagedHandle`. `SdkPlugin.FLOW`/`CAPTURE`/…, `FlowValue.ID`/`LAYOUT_ID`, `CaptureValue.ID`/`open` and
  `BotSettingsWindow.ID` are gone. No SDK code names plugin-basics any more; the dependency stays for the JDK
  value editors.

### Fixed

- **A bot whose package starts with `com.botmaker.` now reports which of its lines is running.** Studio got
  no line from the worked template (`com.botmaker.gamebot`), because every class under `com.botmaker.` was
  skipped as SDK code. Only the SDK's own packages are skipped now. A debug line also carries the bot class
  that wrote it, so Studio's Trace tab can show the block.
- **Picking a point, a region or a colour off the screen** (Point, Rect and Size pills, the eyedropper,
  capturing a picture in 🖼 Manage Pictures):
  - A region dragged past the edge of the frame is clamped to it, instead of reporting negative or oversized
    numbers.
  - A point is the pixel the lens's crosshair boxes. It used to round to the neighbouring pixel half the time.
  - The overlay stays above a fullscreen game instead of opening behind it.
  - While dragging, a readout shows the region `x, y   w × h` that will be written; the point readout now also
    shows the desktop numbers when the call reads desktop pixels.
  - Every overlay says what to do in a corner, and a right-click cancels it as Esc does.
  - A failed grab says so, instead of doing nothing. On Wayland the message names the screenshot programs
    that work.
  - The overlay opens faster: the frame is no longer encoded to PNG and decoded again first.
  - "Picking on the whole desktop instead" messages read as two sentences.
- **🎯 Capture Source:**
  - A source narrowed to a region is read as that region of its window, screen or emulator. It used to read
    as the whole desktop everywhere in the editor: pixel editors, captures and the pilot all looked at the
    desktop instead.
  - Monitor tiles are numbered as the bot numbers monitors. "Screen 2" could write a bot that read screen 1
    when JavaFX and the OS listed monitors in different orders.
  - The window opens on the project's current source, region included, instead of on the whole desktop.
  - The region fields empty when another tile is clicked, instead of narrowing it with numbers meant for the
    last one. A double-click keeps a typed region.
  - **Draw…** beside the region fields grabs the selected source and lets you drag the region on it;
    **Whole** clears it. The status line names the region that was written.
  - The desktop and the monitor thumbnails come from one grab instead of two. A window listed twice under
    one title shows once. A tile whose preview failed says "No preview" instead of "…" for ever.
  - "Another window or screen…" from a pill's pick menu shows no region row, since it chooses only where to
    pick.
- **✂ Capture Templates:**
  - On a scaled (HiDPI) screen the drawing surface, the object cutter and the toolbar sit over the window
    instead of off to the right and too large. An emulator frame is no longer shrunk by the screen's scale.
  - A picture no longer risks catching the drawing surface's tint and control bar: the save waits for the
    surface to leave the screen before grabbing.
  - The naming dialog and warnings open above a fullscreen game instead of behind it, owned by the editor.
  - Oval pictures have a smooth edge instead of a stair-stepped one.
  - Capture many: Ctrl+Z removes the region drawn last.
  - Capture object: undoing the first box goes back to drawing a box instead of leaving nothing to refine.
  - The toolbar's size readout follows the window when it is resized between captures, and shows the size
    a picture records.
- **🖼 Manage Pictures:**
  - *Replace image ▸ Capture a new picture…* captures from the project's capture source, the way Capture
    Templates does, and records that surface's size. It used to crop the whole desktop and record the
    monitor's size, so the bot rescaled the new picture wrongly. The window comes back when the capture is
    cancelled; it used to stay minimised, and because it is modal it blocked Studio.
  - A picture named before names were lowercase (`Ore`) can be renamed to `ore`. The rename refused it as
    taken by itself.
  - A rename whose file move fails puts the `Pictures` constant back, so the bot still finds the picture.
  - The preview shows a replaced picture straight away.
  - A delete that stops part-way says why. The count used to replace the reason.
  - Missing files are found from the `Pictures` constants as well as from the tags. An untagged picture
    deleted in a file manager went unnoticed until a run failed to load it. *Forget them* says which
    constants stayed because something still uses them.
  - Importing a `.bmtemplates` archive files the pictures under their custom tags. The tags arrived
    undeclared, so every imported picture showed as Untagged.
  - Renaming a tag checks the name as you type, the same way a new tag does, and a change of case is
    allowed.
  - Typing in the search box no longer lists the folder and reads the flow on every keystroke.
- **Picture slots and picture rows:**
  - *Clear* is now *Use the placeholder picture*. It wrote `images/.png`, a file no project has, so the bot
    failed to load it at run time.
  - A slot holding something that is not a picture (a variable, a call) shows it as written instead of
    "Choose a picture…".
  - The gallery opens with the current picture selected. A picture out of view (another tag, a search) is
    brought into view, after a capture too.
  - Picking a picture that has no `Pictures` constant yet declares one, so the block reads `Pictures.ORE`
    and follows a later rename. It used to write the path. A recorded click on such a picture does the same.
  - A picture whose file is missing says so in the pill's tooltip.
- **The precision dialog:**
  - Pressing OK without touching the slider keeps a tolerance written by hand. `Precision.of(60)` became 40
    and `12.34` became 12.3.
  - The two counts keep a value above the spinner's usual ceiling instead of lowering it.
  - A pin dropped before there is a target colour is no longer drawn, since it teaches nothing.
  - Picking a new target colour clears the pins, which were measured from the old one.
  - *Target colour…* with no frame yet puts the frame it grabs under the matches too.
  - Only `Pixel`'s own `matchesAt`, `coverage` and `findInRange` hide a knob. Your own method of the same
    name is offered all three.
- **The colour editor:**
  - A colour it cannot read, such as a variable, is shown as written beside the swatch. The swatch alone
    showed its default white, a colour the bot does not use.
  - A colour picked with the eyedropper is written once, not twice.
  - The eyedropper's frozen frame cancels on a right-click too, like every other pick.
- **Input editors:**
  - A direction pad or mouse drawing that selects nothing, because the value is a variable or a call, shows
    the value as written under it.
  - A mouse button with no part on the drawing is selected when you press it on the strip.
  - A hold or wait field takes digits only. A typo in a combination's hold dropped the whole combination on
    OK, and a typo in a step's wait was ignored.
  - The keyboard window takes a key press as soon as it opens. The search box had the focus, so the key was
    typed there.
- **🔀 Activity Flow:**
  - Renaming an outcome keeps its wire. The card dropped the wire before the rename could carry it across.
  - Renaming an activity keeps it in the presets that switch it on.
  - Saving a preset selects the preset just saved, not the one two before it.
  - A saved preset may not be called Everything or Nothing.
  - Dragging from an outcome that already has a wire moves that wire to the card you drop it on; a drop
    anywhere else leaves it where it was. It used to refuse with "remove that wire first". A click on a port
    no longer wires the card to itself.
  - An activity name that differs from another only in case is refused where you type it, in the side panel
    and in the new-activity dialog. It was accepted, and then the flow could not be saved.
  - The go-home and popup ticks and the outcomes hint name what exists: the home method given to
    `Bot.run`, `PopupGuard`, and `ctx.outcome("…")`. They named `GoHome.run()`, `Popups.run()` and `run()`.
- **⚙ Bot Settings:**
  - A number typed into a field and followed straight by Save is kept. It was dropped unless you pressed
    Enter or left the field first.
  - Save with nothing changed writes nothing.
  - Esc cancels.
  - The snippet for a project with no `settings()` names both imports it needs.
- **📋 Project Setup:**
  - It no longer blocks the rest of Studio while open. It used to, which blocked the very toolbar buttons
    its rows sent you to.
  - The capture row has a **Choose…** button that opens 🎯 Capture Source, and the pictures row a
    **Capture…** button that opens ✂ Capture Templates. The checklist refreshes when either closes.
  - The launch target is optional and says so. Start the game from its own launcher (Faugus on Linux, Steam
    or Epic on Windows), or pick an emulator app, which sets it and lets ▶ Launch now start it.
  - A launch target this computer cannot read is no longer ticked ✓. The row names it and offers **Clear**.
  - Esc closes the window.
- **Emulators:**
  - A device slot holding a constant or a variable shows it as written instead of "Choose a device…".
  - Picking an app inside an emulator says on the status line that it also changed what this computer
    launches and where the bot captures from. Both used to change silently.
  - Closing the emulator picker stops a Start or Stop still waiting for the emulator. The wait used to run
    out its whole boot timeout, then open Waydroid diagnostics over whatever you had moved on to.
  - The picker's and Connect a phone's background checks no longer keep Studio running after it closes.
  - Waydroid diagnostics' "Upstream docs" link no longer freezes the dialog while the browser starts.
- **🎮 Remote Pilot:**
  - Pressing 🎮 again keeps the pilot running. Every press used to restart it, which dropped the paired
    phone and killed the game running in background mode.
  - Pressing it while the pairing dialog is open brings that dialog forward instead of opening a second one.
  - **Reset pairing token** now disconnects the phones connected with the old token. They used to stay
    connected, still watching and driving the bot, until they reconnected.
  - Leaving the project closes the pairing dialog, whose address stops working then.
  - The Funnel setup checklist no longer ticks the HTTPS-certificates step while highlighting it as the
    blocker.
  - Background mode's hint no longer points at a Run ▸ Launch Target… menu that does not exist.
  - Stopping the pilot turns off only its own HTTPS Funnel (`tailscale serve --https=443 off`). It ran
    `tailscale funnel reset`, which also removed anything else you served or funnelled through Tailscale.
- **Launch:** the unused launch-target picker and its game-grid dialog are deleted; nothing called them.
  `Target.current()` and `Target.set` are no longer offered in the palette, since no editor can fill either.
- **Vision results and the palette:**
  - A vision result's pill names its type ("Picture match", "Colour match", "Text found"). It said "Last
    picture match" for every call, `ImageFinder.find(…)` included.
  - A `Text` block with an options slot works when dropped from the palette. Studio filled that slot with
    `null`, which threw from `read` and made every search report "no text"; `null` options now mean the defaults.
  - **Text reading options have an editor.** An `OcrOptions` slot or `@Param` is a pill ("English, lines, ×2")
    opening a dialog: languages, whole lines or single words, only these characters (with *Digits only*), how
    much to enlarge, the clean-up, light text on a dark background, and **Try it**, which reads the bot's
    capture source with those settings. A dropped block starts on what `Text` reads with by default, and a
    chain you wrote (`OcrOptions.defaults().withUpscale(3.0)`) is read as its value.
  - `Time.now(ZoneId)` and `Time.setDefaultTimeZone(ZoneId)` take the `null` a dropped block is written with:
    `now` uses the default timezone, and `setDefaultTimeZone` goes back to the system one instead of throwing.
  - Waits and timeouts dropped from the palette wait. Each timeout call has a `Duration` shape that the palette
    now leads with — `ImageWaiter.waitFor`/`waitUntilGone`/`waitAndClick`, `Text.waitFor`/`waitForGone`,
    `Pixel.waitFor`/`waitForGone`, `Game.waitForLaunch`/`waitForDefaultSource`/`launchAndWait`,
    `Target.waitForLaunch` — and a new `Duration` starts at one second. The seconds and milliseconds shapes
    started at `0` and gave up at once; they stay, one step away in the same menu.
  - The Flow menu (`Flows`) is no longer offered. A dropped `use` was written `Flows.use(null)` and cleared the
    bot's flow; Bot ▸ Activities (`active`, `enable`, `disable`, with the activity picker) covers the rest.
- **Desktop picks work on GNOME and Sway under Wayland** wherever a bot's own capture does: the plugin reads
  the desktop through shared's capture, which now knows grim and gnome-screenshot as well as Spectacle.
- **Renaming a picture in 🖼 Manage Pictures no longer breaks the bot.** It renamed `Pictures.ORE` at every
  use and left the constant itself called `ORE`, so the bot stopped compiling. The constant and every use are
  renamed together now, and a rename that would not compile is refused before the file moves. Deleting a
  used picture points its uses elsewhere and then removes its constant; a static import of a picture is
  found too.
- **A captured or imported picture gets its `Pictures` constant**, so a block that picks it reads
  `Pictures.ORE` rather than the path. A path you typed in your own code is yours and is no longer rewritten.
- **Picking a colour on screen sets it.** A click on the frozen frame threw and changed nothing: closing the
  sampler forgot the pixel under the pointer before it was read.

### Removed

- **The SDK's own Duration editor.** Basics draws the JDK types; a Duration slot gets basics' picker (presets,
  spinners that carry, the length in words), so a slot no longer asks which of two editors to use. `Color`'s
  eyedropper stays, as an alternative to basics' swatch.

## [1.1.17] — 2026-09-27

### Added

- **`Sound.miaou()`** (`api.sound`, palette category *Sound*): meows like the Scratch cat and waits until it
  is done. The sound is synthesised, so nothing is recorded or bundled; on a machine with no audio output it
  plays nothing and says so once.
- **Every key a keyboard has.** `Key` gains the US punctuation keys (`BACKQUOTE` … `SLASH`), `HOME`, `END`,
  `PAGE_UP`, `PAGE_DOWN`, `INSERT`, `CAPS_LOCK`, `NUM_LOCK` and the numpad (`NUMPAD_0` … `NUMPAD_9`, the four
  operators, `NUMPAD_DECIMAL`, `NUMPAD_ENTER`), appended so no existing constant moves. Windows has no key code
  of its own for the numpad's Enter, so there `NUMPAD_ENTER` is `ENTER`. `Key.label()` is the text on the cap.
- **`Direction` diagonals**: `NORTH_EAST`, `NORTH_WEST`, `SOUTH_EAST`, `SOUTH_WEST`.
- **`Combo`**, keys pressed together as one value (`Combo.of(Key.CTRL, Key.S)`, read as `Ctrl+S`), and
  `Keyboard.combo(Combo)` / `combo(CaptureSource, Combo)`. Recording Ctrl+S writes it. `combo(Key...)` is kept
  and still works; the palette leads with the `Combo` shape.

### Changed

- **A `Key` is picked on a drawn keyboard**: click a cap, press the key, or search ("page", "num 5"). It was a
  dropdown of constant names. A **`Combo`** is picked on the same keyboard: Ctrl, Alt, Shift and Meta toggle
  beside one other key, or press the whole combination at once; it is written modifiers first.
- **A `MouseButton` is picked on a drawn mouse**: click the left or right button, the wheel or a side button, or
  click the strip under it with the button you mean. **The direction pad has its diagonals**, one square each.

- **Screen picks ask where to pick.** Point, Rect, Size and the colour eyedropper open a small menu — the bot's
  own source, another window or screen, or the whole desktop — and pick on a frozen frame of it. A value in a
  call that takes a capture source is written relative to the chosen surface, so it survives the window moving;
  one in a call that takes desktop pixels (`Mouse.click(Point)`) is written in desktop pixels. A Parameters row's
  pill says "in window". The eyedropper's magnifier and ΔE spread work on every surface.
- **Precision shows what it matches.** The dialog opens on a frozen frame (switchable to any window or screen;
  Ctrl+scroll zooms, middle-drag pans) with every pixel within ΔE of the target tinted and each blob boxed —
  solid when it is big enough, dashed grey when it is too small — and the coverage against `minCount` under it.
  The target is the `Color` passed beside the precision, read by the host; an eyedropper stands in where that
  cannot be read. The tolerance is shown as the darkest and lightest colours it accepts, and *Should match* /
  *Should not* pins set ΔE to the smallest value that takes every good pin, naming a bad one it cannot keep
  out. A taught ΔE keeps its tenth; a dragged one still lands on a whole number.

## [1.1.16] — 2026-09-26

No source changes since v1.1.15; re-released for updated upstream pins.

- **Fixed: the Activity Flow window can always be closed.** When the flow cannot be saved (the project has no
  `Sdk.java`, or its flow was written by hand), Close asks whether to close without saving. Before, the
  window refused to close. The message about a missing `Sdk.java` no longer promises that adding the SDK
  creates the file.
- **A project with no `Sdk.java` gets one.** Studio writes `plugins/sdk/Sdk.java` (an empty flow, the whole
  desktop as the capture source) and `plugins/sdk/Pictures.java` as soon as the SDK is in a project that has
  neither, so the Activity Flow window no longer carries a *Create Sdk.java* button. Add `Sdk.class` to
  `Bot.run(…)` in `main` yourself; Studio never edits `main`. Picking a capture source in a project without
  the file still creates it, instead of the pick going nowhere. Needs studio-api 0.3.0.

This is **2.0.0**, the one release that removes `api.*` elements. From it on, never-delete applies:
`api.*` only grows.

**Built against studio-api 0.3.0** (`TypeRef` asks by class, a slot's call is an `Executable`), so it needs
a Studio released with that contract. Nothing under `api.*` changes for it:

- **Call-site editors claim the resolved call, and type editors the class.** The Steam, Epic, launch,
  setting, emulator, activity and outcome editors match the method Studio resolved, so a namesake `Game` in
  another package is no longer claimed and `game.launch(…)` on a variable is. A launch flag starts at the
  overload's own varargs rather than at a per-name table. The `Duration` and `Color` editors match
  `java.time.Duration` and `java.awt.Color` by class; a bot class called `Duration` is not theirs. Every
  method name is checked against its class when the editors load (`CallSitesTest`).

### BREAKING

Every older way of writing an activity or a flow is gone. A bot's flow is the `Flow` value its
`plugins/sdk/Sdk.java` returns, and its `main` is `Bot.run(goHome, Sdk.class)`.

| Removed | Use instead |
|---|---|
| `api.bot.Activity<O>` (subclass per activity) | a `public static Outcome body(ActivityContext ctx)`, named in the flow as `Flow.activity(Collect::body, …)` |
| `Activity.enable/disable/setEnabled(String)` | `Activities.enable/disable/setEnabled(String)` |
| `Activities.define(name, ctx -> …)` | a body method, named in the flow by method reference |
| `api.flow.FlowGraph` (`load`, `run`, `walk`, `of`, `node`, `route`, `Node`, `Route`) | `Bot.run(goHome, Sdk.class)` walks the installed `Flow` |
| `FlowGraph.run(Main.class, goHome)` inside `Bot.start` | `Bot.run(goHome, Sdk.class)` |
| `api.flow.PopupCheck`, `api.flow.Recovery` | `Flow.Activity.popupCheck()` and `goHome()`, booleans on the activity |
| `Bot.run(Class<?> anchor, Runnable goHome, Class<?>... values)` | `Bot.run(Runnable goHome, Class<?>... values)`; the anchor found generated activity classes, which no longer exist |
| `com.botmaker.sdk.api.meta.{ReplacedBy, Replaces, Since}` | `com.botmaker.plugin.api.meta.ReplacedBy` |
| `BotSettings.defaultCaptureSource()` | `Source.current()` |

A pre-2026-08-29 project whose activities are generated `<package>.activities.<Name>` classes no longer
runs them. Move each `run()` into a body method and name it in the flow.

### Added

- **`Activities.enable`, `disable`, `setEnabled`**, beside `active`: switching the flow's activities on
  and off by name, which `ctx.disable()` also calls.
- **`Mouse.doubleClick`, `rightClick`, `middleClick(CaptureSource, x, y)` and
  `Mouse.drag(CaptureSource, Point, Point, durationMs)`**: the same gestures as the `Point` forms, relative to
  a capture source's top-left corner, so a recording made over a window replays wherever the window is.
- **Studio's recorder writes this SDK's calls.** Twelve methods carry `@Records` — `Mouse.click` and the four
  above, `scrollUp`/`scrollDown`, `Keyboard.type`/`tap`/`combo`, `Wait.time`, `ImageClicker.click(ImageTemplate)`
  and `ImageWaiter.waitFor(ImageTemplate, int)` — and a click on one of the project's pictures is recognised
  as that picture.
- **`CaptureSource.region(CaptureSource of, Rect sub)`**, the same narrowing as `of.region(sub)` written as
  one call. It is how Studio writes a picked region, since it writes a value as a factory call, never a
  chain.
- **Studio reads a capture source as a value.** `Source.current()`, `CaptureSource.desktop()`,
  `.monitor(i)`, `.window("t")`, `new EmulatorSource("n")` and `CaptureSource.region(…)` are each declared to
  the host, so the capture picker, the pilot and the editors' frame grab read the project's source without
  this plugin parsing it, and a recorded click writes `Mouse.click(Source.current(), x, y)` with its import.
  `ImageTemplateGroup.of(…)` is declared the same way.
- **Studio reads the chains you write by hand.** `CaptureSource.window("Game").region(r)` and
  `Precision.TIGHT.minArea(400)` (and `.tolerance(d)`, `.minCount(n)`) are declared to the host as
  instance-method factories (`CaptureTypes.REGION_CHAIN`, `SdkTypes.PRECISION_WITHERS`), so they draw as
  editable pills. Studio reads them and never writes them: an edit is written as
  `CaptureSource.region(source, rect)` or `new Precision(…)`.

### Changed

- **Every call a value is written as is looked up as a real method.** `FlowTypes` and `CaptureTypes`
  hand the host the `Method` (or, for an emulator, the constructor) that writes each value, and derive
  their parts from its parameters, so the two cannot disagree. A renamed factory now fails this plugin's
  own tests instead of a bot's build.
- **The plugin half moved to `com.botmaker.sdk.plugin`.** What was `com.botmaker.sdk.internal.plugin`,
  `com.botmaker.sdk.internal.authoring` and `com.botmaker.sdk.authoring` is now one `plugin` package tree
  (`types`, `editors`, `pictures`, `screen`, `source`, `pilot`, `flow`, …). None of it was under contract
  and a bot never needed it. `TemplateNames` moved to `internal.vision`. A bot that imported
  `com.botmaker.sdk.authoring.TemplateLibrary` must drop that import.
- **The duration editor edits a length and nothing else.** Its *Random range* toggle rewrote `Wait.time(x)`
  into `Wait.between(a, b)` through the call's Java text, which Studio no longer hands a plugin;
  `Wait.between` is in the palette. The editor reads and writes a `Duration` value, which Studio writes as
  `Duration.ofMillis(n)`.
- **The precision editor shows a hand-written wither chain as written** (`Precision.TIGHT.minArea(400)`)
  and opens its dialog on the defaults, rather than parsing the chain. Its preview no longer takes the colour
  from the call's `new Color(…)` argument; sample one from the game.

### Removed

- **⏺ Record Macro and ⏺ Record at cursor.** Recording is Studio's: its overlay HUD records and inserts at the
  cursor, writing the calls above.
- **`Flow.Edge.NEXT` and `Flow.Edge.DISABLED`**, the two outcomes every activity has without declaring them,
  plus `Edge.outcomeOrNext()` and `Edge.isDisabled()`. They were the constants of an editor-only record,
  `FlowEdgeModel`, which is gone: the flow editor now holds the same `Flow.Edge` a bot's `Sdk.java` writes.

### Fixed

- **The canvas's "managed value" notes and the 📋 Project Setup tooltip name the right place.** The flow's
  note pointed at "✂ Activity Flow" (the button is 🔀), the capture source's at "Project ▸ Settings" (it is
  🎯 Capture Source), and the tooltip still listed a reference resolution the checklist no longer has.
- **The Remote Pilot no longer drops a message for a window title with a newline or tab in it**, nor a
  match whose confidence was never computed. Both produced text the phone could not parse, and it
  discarded the message without a word. A missing confidence is now sent as `0`.
- **`Flow.limits(0, …)` means no step limit, as documented.** The walk treated `0` as "stop before the
  first activity".
- **The palette offers `Activities` and `Flows`.** Both carried `@Palette` but were missing from the
  plugin's hand-written class list. The list is gone: the host now catalogues every `@Palette` class in
  the SDK's jar, so an annotated class cannot be left out again.
- **An activity with no method yet is written as `ActivityBody.NONE` again**, and reads back as a card with
  no body. Since the codecs went, the flow wrote a blank body as nothing at all, which declined the whole
  flow — so a flow holding a freshly drawn card could not be saved.
- **Studio can read the flow at all.** The five records a `Flow` is written as (`Flow.of`,
  `Flow.activity`, `Flow.edge`, `Flow.preset`, `Flow.limits`) are handed to the host through the
  contract's new `componentTypes()`; they had no way to reach it.

### Added

- **`Bot.run(anchor, goHome, Sdk.class)` — the whole of a bot's `main`.** It installs every `@Managed` value
  the classes you name declare, then starts the flow. What it replaces is a hand-written `Sdk.install()`:
  one line per plugin, in a file you own, and a bot that lost that line ran with no flow and said nothing.
  Your bot still *names* each plugin's values class — javac checks that — and no longer says what to do with
  it.

  ```java
  public final class Gamebot extends Bot {

      public static void main(String[] args) {
          run(Gamebot.class, Gamebot::goHome, Sdk.class);
      }
  }
  ```

  `Sdk.install()` still works and is not deprecated: it is your file, and `Flows.use` and `Source.set` are
  unchanged.

### Changed

- **`Bot` is no longer `final`** and has a `protected` constructor, so `extends Bot` lets the entry point
  above read as one line. `Bot.run(…)` spelled in full does the same thing for a bot that does not extend
  it. Nothing that compiled before stops compiling.
- **The SDK no longer ships `Sdk.java` and `Pictures.java` for the host to copy in.** A new project gets
  them from the template it is created from. Adding the SDK to a project that has neither brings neither —
  the flow window offering to write one is owed and not in this release.
- **`SdkPlugin` no longer declares a parameter section**, and no longer answers a parameter row or a
  parameter edit. The contract surface is deleted: the SDK's group was the only one in existence, it declared
  no rows, and `botmaker-plugin-basics`' `ParameterStore.declare` had no caller — so what the Parameters
  window read out of this plugin was a pre-2026-09-17 project's JSON and nothing else. **Nothing changes for
  a bot**, and nothing is lost in the editor: a parameter is a `@Param` field in your own Java, and one this
  plugin wants for itself goes in `plugins/sdk/Sdk.java`, which the window already reads.
- **The plugin contract is a `compile` dependency**, so it reaches your bot rather than stopping at this
  jar. `@Param` and `@Managed` moved onto the contract and sit on your *own* fields and methods, so your bot
  needs that jar to compile at all; at `provided` it resolved no copy and failed on its own `@Param` line.
  Nothing about how a plugin links changes — `PluginLoader` is parent-first for `com.botmaker.plugin.api.**`,
  so a plugin still links the host's copy and there is one `Class` on both sides. **The one thing to know:**
  do not declare `botmaker-studio-api` yourself beside a plugin that brings it, or nearest-wins pins you to a
  contract version your plugin was never built against.
  **Your bot's imports change with it**: `com.botmaker.plugin.basics.params.Param` is now
  `com.botmaker.plugin.api.params.Param`, `…basics.managed.Managed` is `…api.managed.Managed`, and
  `@Param(min, max)` are numbers, so `min = "1"` becomes `min = 1`.
- **🎯 Capture Targets is 🎯 Capture Source, and it picks one thing.** A project kept a *list* of targets in
  `capture.json` with one marked default; that file is deleted and a project's capture source is the
  expression `Sdk.captureSource()` returns, which is one source. So the list manager is the picker it always
  opened. Nothing read the other entries.
- **Nothing is snapped to a reference resolution before a capture.** It came from `capture.json` too, and
  each picture already records the size it was authored at in its own sidecar — which is what the matcher
  rescales against. *Project Setup* has two required steps rather than three for the same reason.

- **Otherwise nothing changes for a bot.** The SDK's plugin half was recompiled against the plugin
  contract's new package layout (`com.botmaker.plugin.api.slot`, `.parameters`, `.toolbar`, `.source`,
  `.value`). No `api.*` type, method or behaviour changed — japicmp holds that — and a bot never writes a
  contract name down.

## [1.1.15] — 2026-09-23

This is **2.0.0**, the one release that removes `api.*` elements. From it on, never-delete applies:
`api.*` only grows.

### BREAKING

Every older way of writing an activity or a flow is gone. A bot's flow is the `Flow` value its
`plugins/sdk/Sdk.java` returns, and its `main` is `Bot.run(goHome, Sdk.class)`.

| Removed | Use instead |
|---|---|
| `api.bot.Activity<O>` (subclass per activity) | a `public static Outcome body(ActivityContext ctx)`, named in the flow as `Flow.activity(Collect::body, …)` |
| `Activity.enable/disable/setEnabled(String)` | `Activities.enable/disable/setEnabled(String)` |
| `Activities.define(name, ctx -> …)` | a body method, named in the flow by method reference |
| `api.flow.FlowGraph` (`load`, `run`, `walk`, `of`, `node`, `route`, `Node`, `Route`) | `Bot.run(goHome, Sdk.class)` walks the installed `Flow` |
| `FlowGraph.run(Main.class, goHome)` inside `Bot.start` | `Bot.run(goHome, Sdk.class)` |
| `api.flow.PopupCheck`, `api.flow.Recovery` | `Flow.Activity.popupCheck()` and `goHome()`, booleans on the activity |
| `Bot.run(Class<?> anchor, Runnable goHome, Class<?>... values)` | `Bot.run(Runnable goHome, Class<?>... values)`; the anchor found generated activity classes, which no longer exist |
| `com.botmaker.sdk.api.meta.{ReplacedBy, Replaces, Since}` | `com.botmaker.plugin.api.meta.ReplacedBy` |
| `BotSettings.defaultCaptureSource()` | `Source.current()` |

A pre-2026-08-29 project whose activities are generated `<package>.activities.<Name>` classes no longer
runs them. Move each `run()` into a body method and name it in the flow.

### Added

- **`Activities.enable`, `disable`, `setEnabled`**, beside `active`: switching the flow's activities on
  and off by name, which `ctx.disable()` also calls.
- **`Mouse.doubleClick`, `rightClick`, `middleClick(CaptureSource, x, y)` and
  `Mouse.drag(CaptureSource, Point, Point, durationMs)`**: the same gestures as the `Point` forms, relative to
  a capture source's top-left corner, so a recording made over a window replays wherever the window is.
- **Studio's recorder writes this SDK's calls.** Twelve methods carry `@Records` — `Mouse.click` and the four
  above, `scrollUp`/`scrollDown`, `Keyboard.type`/`tap`/`combo`, `Wait.time`, `ImageClicker.click(ImageTemplate)`
  and `ImageWaiter.waitFor(ImageTemplate, int)` — and a click on one of the project's pictures is recognised
  as that picture.
- **`CaptureSource.region(CaptureSource of, Rect sub)`**, the same narrowing as `of.region(sub)` written as
  one call. It is how Studio writes a picked region, since it writes a value as a factory call, never a
  chain.
- **Studio reads a capture source as a value.** `Source.current()`, `CaptureSource.desktop()`,
  `.monitor(i)`, `.window("t")`, `new EmulatorSource("n")` and `CaptureSource.region(…)` are each declared to
  the host, so the capture picker, the pilot and the editors' frame grab read the project's source without
  this plugin parsing it, and a recorded click writes `Mouse.click(Source.current(), x, y)` with its import.
  `ImageTemplateGroup.of(…)` is declared the same way.
- **Studio reads the chains you write by hand.** `CaptureSource.window("Game").region(r)` and
  `Precision.TIGHT.minArea(400)` (and `.tolerance(d)`, `.minCount(n)`) are declared to the host as
  instance-method factories (`CaptureTypes.REGION_CHAIN`, `SdkTypes.PRECISION_WITHERS`), so they draw as
  editable pills. Studio reads them and never writes them: an edit is written as
  `CaptureSource.region(source, rect)` or `new Precision(…)`.

### Changed

- **Every call a value is written as is looked up as a real method.** `FlowTypes` and `CaptureTypes`
  hand the host the `Method` (or, for an emulator, the constructor) that writes each value, and derive
  their parts from its parameters, so the two cannot disagree. A renamed factory now fails this plugin's
  own tests instead of a bot's build.
- **The plugin half moved to `com.botmaker.sdk.plugin`.** What was `com.botmaker.sdk.internal.plugin`,
  `com.botmaker.sdk.internal.authoring` and `com.botmaker.sdk.authoring` is now one `plugin` package tree
  (`types`, `editors`, `pictures`, `screen`, `source`, `pilot`, `flow`, …). None of it was under contract
  and a bot never needed it. `TemplateNames` moved to `internal.vision`. A bot that imported
  `com.botmaker.sdk.authoring.TemplateLibrary` must drop that import.
- **The duration editor edits a length and nothing else.** Its *Random range* toggle rewrote `Wait.time(x)`
  into `Wait.between(a, b)` through the call's Java text, which Studio no longer hands a plugin;
  `Wait.between` is in the palette. The editor reads and writes a `Duration` value, which Studio writes as
  `Duration.ofMillis(n)`.
- **The precision editor shows a hand-written wither chain as written** (`Precision.TIGHT.minArea(400)`)
  and opens its dialog on the defaults, rather than parsing the chain. Its preview no longer takes the colour
  from the call's `new Color(…)` argument; sample one from the game.

### Removed

- **⏺ Record Macro and ⏺ Record at cursor.** Recording is Studio's: its overlay HUD records and inserts at the
  cursor, writing the calls above.
- **`Flow.Edge.NEXT` and `Flow.Edge.DISABLED`**, the two outcomes every activity has without declaring them,
  plus `Edge.outcomeOrNext()` and `Edge.isDisabled()`. They were the constants of an editor-only record,
  `FlowEdgeModel`, which is gone: the flow editor now holds the same `Flow.Edge` a bot's `Sdk.java` writes.

### Fixed

- **The canvas's "managed value" notes and the 📋 Project Setup tooltip name the right place.** The flow's
  note pointed at "✂ Activity Flow" (the button is 🔀), the capture source's at "Project ▸ Settings" (it is
  🎯 Capture Source), and the tooltip still listed a reference resolution the checklist no longer has.
- **The Remote Pilot no longer drops a message for a window title with a newline or tab in it**, nor a
  match whose confidence was never computed. Both produced text the phone could not parse, and it
  discarded the message without a word. A missing confidence is now sent as `0`.
- **`Flow.limits(0, …)` means no step limit, as documented.** The walk treated `0` as "stop before the
  first activity".
- **The palette offers `Activities` and `Flows`.** Both carried `@Palette` but were missing from the
  plugin's hand-written class list. The list is gone: the host now catalogues every `@Palette` class in
  the SDK's jar, so an annotated class cannot be left out again.
- **An activity with no method yet is written as `ActivityBody.NONE` again**, and reads back as a card with
  no body. Since the codecs went, the flow wrote a blank body as nothing at all, which declined the whole
  flow — so a flow holding a freshly drawn card could not be saved.
- **Studio can read the flow at all.** The five records a `Flow` is written as (`Flow.of`,
  `Flow.activity`, `Flow.edge`, `Flow.preset`, `Flow.limits`) are handed to the host through the
  contract's new `componentTypes()`; they had no way to reach it.

### Added

- **`Bot.run(anchor, goHome, Sdk.class)` — the whole of a bot's `main`.** It installs every `@Managed` value
  the classes you name declare, then starts the flow. What it replaces is a hand-written `Sdk.install()`:
  one line per plugin, in a file you own, and a bot that lost that line ran with no flow and said nothing.
  Your bot still *names* each plugin's values class — javac checks that — and no longer says what to do with
  it.

  ```java
  public final class Gamebot extends Bot {

      public static void main(String[] args) {
          run(Gamebot.class, Gamebot::goHome, Sdk.class);
      }
  }
  ```

  `Sdk.install()` still works and is not deprecated: it is your file, and `Flows.use` and `Source.set` are
  unchanged.

### Changed

- **`Bot` is no longer `final`** and has a `protected` constructor, so `extends Bot` lets the entry point
  above read as one line. `Bot.run(…)` spelled in full does the same thing for a bot that does not extend
  it. Nothing that compiled before stops compiling.
- **The SDK no longer ships `Sdk.java` and `Pictures.java` for the host to copy in.** A new project gets
  them from the template it is created from. Adding the SDK to a project that has neither brings neither —
  the flow window offering to write one is owed and not in this release.
- **`SdkPlugin` no longer declares a parameter section**, and no longer answers a parameter row or a
  parameter edit. The contract surface is deleted: the SDK's group was the only one in existence, it declared
  no rows, and `botmaker-plugin-basics`' `ParameterStore.declare` had no caller — so what the Parameters
  window read out of this plugin was a pre-2026-09-17 project's JSON and nothing else. **Nothing changes for
  a bot**, and nothing is lost in the editor: a parameter is a `@Param` field in your own Java, and one this
  plugin wants for itself goes in `plugins/sdk/Sdk.java`, which the window already reads.
- **The plugin contract is a `compile` dependency**, so it reaches your bot rather than stopping at this
  jar. `@Param` and `@Managed` moved onto the contract and sit on your *own* fields and methods, so your bot
  needs that jar to compile at all; at `provided` it resolved no copy and failed on its own `@Param` line.
  Nothing about how a plugin links changes — `PluginLoader` is parent-first for `com.botmaker.plugin.api.**`,
  so a plugin still links the host's copy and there is one `Class` on both sides. **The one thing to know:**
  do not declare `botmaker-studio-api` yourself beside a plugin that brings it, or nearest-wins pins you to a
  contract version your plugin was never built against.
  **Your bot's imports change with it**: `com.botmaker.plugin.basics.params.Param` is now
  `com.botmaker.plugin.api.params.Param`, `…basics.managed.Managed` is `…api.managed.Managed`, and
  `@Param(min, max)` are numbers, so `min = "1"` becomes `min = 1`.
- **🎯 Capture Targets is 🎯 Capture Source, and it picks one thing.** A project kept a *list* of targets in
  `capture.json` with one marked default; that file is deleted and a project's capture source is the
  expression `Sdk.captureSource()` returns, which is one source. So the list manager is the picker it always
  opened. Nothing read the other entries.
- **Nothing is snapped to a reference resolution before a capture.** It came from `capture.json` too, and
  each picture already records the size it was authored at in its own sidecar — which is what the matcher
  rescales against. *Project Setup* has two required steps rather than three for the same reason.

- **Otherwise nothing changes for a bot.** The SDK's plugin half was recompiled against the plugin
  contract's new package layout (`com.botmaker.plugin.api.slot`, `.parameters`, `.toolbar`, `.source`,
  `.value`). No `api.*` type, method or behaviour changed — japicmp holds that — and a bot never writes a
  contract name down.

## [1.1.14] — 2026-09-21

### Changed

- **Nothing changes for a bot.** The SDK's plugin half was recompiled against the plugin contract's new
  package layout (`com.botmaker.plugin.api.slot`, `.parameters`, `.toolbar`, `.source`). No `api.*` type,
  method or behaviour changed, and a bot never writes a contract name down — this line exists so the version
  bump has a reason on it.

## [1.1.13] — 2026-09-21

No source changes since v1.1.12; re-released for updated upstream pins.

### Added

- **Your flow is a value in your own Java: `Flow`, `Flow.Activity`, `Flow.Edge`, `Flow.Limits`.** The SDK
  gives your project a file — `plugins/sdk/Sdk.java` — with a `@Managed("flow")` method that returns one,
  and BotMaker rewrites that one expression when you draw. Everything you add to the file survives.

- **An activity's body is a method reference: `Flow.activity(Collect::body, "Collect", …)`.** That is the
  point of the change. `Activities.define("Collect", …)` matched a string in a JSON file against a string in
  a Java call, so renaming or deleting the method compiled fine and the flow quietly took the `DISABLED`
  wire three screens into a run. `Collect::body` is resolved by javac, so the same rename **fails the
  build**, naming the file. The new type is `ActivityBody`, an ordinary functional interface.

- **`Flows.use(Flow)`** — the whole hand-off, one static call from the `install()` in the file you were
  given, which your `main` calls. No reflection, no service loader, no file.

- **The capture source is a value too**, `@Managed("capture")` in the same file, installed through the
  `Source.set` that has always existed. *Capture Targets ▸ Apply* and the overlay's "point the bot here"
  button both write it, beside the two files they already wrote.

- **`ActivityBody.NONE`** — the body of an activity you have drawn but not written yet. Drawing the flow
  first is an ordinary way to work, so the card has to be sayable: it is a node like any other, it does
  nothing, and the run takes the wire it would take for one switched off.

### Changed

- **✂ Activity Flow reads and writes `Sdk.flow()`, not `activities.json`.** Drawing changes one expression
  in your own source — one hunk in `git diff`, one entry in the project's history — and everything you wrote
  around it survives. A `flow()` body you wrote by hand is shown empty and **left alone**: the editor says
  so on its status line and refuses to save over it.

- **Where the cards sit is not in your source.** The graph is Java and committed; the positions go to
  `src/main/resources/plugins/com.botmaker/sdk/flow-layout.json`, which both templates gitignore, so
  dragging a node never shows up in a diff. A clone without the file opens on an auto-arranged canvas.

- **A flow carries its enable flags and its presets.** `Flow.Activity.enabled()` is part of what the bot
  does, so it is in the bot's own source; a saved preset is a named set of those flags, so it travels beside
  them rather than being lost the moment the project is cloned.

- **The side panel has a "Runs" box** — the method reference this card's work is written as. It is checked
  as you type against the same rule the file is read back with, so a value the editor accepts is never one
  it then shows read-only.

- **The flow no longer validates generated field names.** An activity's enable flag and a project's
  variables used to become fields of one generated class, so their names had to be unique identifiers in one
  namespace. Neither generates a field now, so javac is what has an opinion, and the editor checks only the
  names it is still the author of.

- **A bot runs from the flow it installed, not from `activities.json`.** `FlowGraph.load` and
  `FlowGraph.run` walk `Flows.installed()`. An activity whose body the flow names is run directly — the
  method reference javac resolved — and only one that names none is still looked for by the old convention
  at `<your package>.activities.<Name>`, so bots written the older way keep running. The old lookup is asked
  **only** about the activities that need it, so a bot whose bodies are all named starts silently rather
  than reporting, once per activity per start, that it has no body for one written three lines away.

- **`ActivityContext`'s constructor is public.** A body is a `public static Outcome body(ActivityContext
  ctx)` in your own file, so a plain JUnit test can call it: `assertEquals("BAG_FULL",
  Collect.body(new ActivityContext("Collect")).name())`. That is the thing the method-reference design
  buys, and it needed a constructor to be reachable.

- **`Flows.enabled(name)`** — whether the installed flow has an activity switched on. An activity the flow
  does not mention reads as **on**, which is the answer `Settings.enabled` gave for a name with no entry: a
  bot may define an activity that is not on the canvas at all.

- **`Activities.define(String, …)` is deprecated**, with a `@ReplacedBy` pointing at `Flow.activity`. It
  still works and still registers a body by name; the name is exactly the link the method reference
  replaces. Move the lambda into a `public static Outcome body(ActivityContext ctx)` and name that.

- **Your picture class says it is managed, instead of Studio guessing.** Until now Studio locked every
  `static final ImageTemplate` field it found anywhere, and treated a class of nothing but those as owned
  whole by *🖼 Manage Pictures*. So a bot that kept one picture beside ordinary code was locked out of that
  code, and a second class of pictures could not be told from the first. The class carries
  `@Managed("pictures")` now and only the class that carries it is refused; a picture constant you write
  yourself, anywhere else, is yours to edit. The SDK **ships that file** (`plugins/sdk/Pictures.java`), so
  the class is one this plugin owns rather than one it hoped you had: picture renames searched for
  `Templates.ORE` before, in bots whose author had called theirs something else, and found nothing.

### Removed

- **`activities.json`, and everything that read or wrote it.** `Authoring.readModel`, `writeModel`,
  `modelJson` and `readSchemaVersion`; `ProjectModel`, `FlowModel`, `FlowNodeModel`, `PresetModel`,
  `ActivityModel` and `VariableModel`; `internal.config.ProjectData`; `internal.config.SdkGrammar` and its
  `META-INF/services` registration; `AuthoringMixins` and `ValueJson`.

  **There is no migration, and that is deliberate** — a project written before this reads as having no
  flow, which is a state the editor can show and offer to fix, where a converter would be a second reader
  of a format nothing writes. Nothing deletes anyone's `activities.json`; it is simply not read.

  `Authoring.SCHEMA_FIELD` survives, because `capture.json` carries the same stamp.

### Added

- **The SDK's eight value types read their own Java back.** A picture, a precision, a point, a rectangle, a
  size and the three enums could all be *written* into a user's `@Param` field and none of them could be
  read, so the editor listed them read-only and could only ever offer to overwrite. Each inverse now sits in
  the same expression as the literal it undoes. They recognise **only** what the SDK emits — `Point.of(3,
  4)` and `Precision.TIGHT.minArea(400)` mean the same thing and are declined, because the author wrote
  those on purpose and the window shows them as written. An enum constant this build does not have is
  declined rather than parsed: `Direction.UP` would otherwise read back as `NORTH`.

- **Picture constants are managed by 🖼 Manage Pictures.** A `static final ImageTemplate` field is shown in
  the editor with its thumbnail and cannot be edited on the canvas, which says to use that window — the one
  that renames the file, the constant and every use of it together. A class of nothing but picture constants
  (the template's `Pictures`) is read-only as a whole.

### Changed

- **A duration, a colour and a precision are edited the same way everywhere.** Each of them drew one control
  in the Parameters window and a different one on a block — four boxes written on every keystroke against a
  pill committing on OK, a hex string against a constructor call, three stored numbers against the shortest
  exact Java. A value is written as Java in both places now, so there is one control and one spelling. Two
  consequences worth naming: a colour the editor cannot write back (`Color.RED`, a variable) leaves the
  swatch alone instead of showing white, and a duration in the Parameters window commits when you press OK
  rather than as you type.

- **`VariableModel`'s type is a `ValueForm`.** The component is called `form` and the stored file still calls
  it `type`, so every project on disk reads unchanged; `ValueJson` writes the `type`/`shape`/`list` object it
  always wrote and reads it back through plugin-basics' `StoredForms`. `VariableModel.of` and
  `LiteralWriter`'s four methods take a form too. The contract deleted `ValueChoice` and `ValueShape` on
  2026-09-20 — `api.*`'s never-delete rule does not reach these, which are `authoring` and `internal`.

- **`VariableModel.fromWire` and `listShapeOf` are gone, and so is the question they answered.** A stored
  `ANY_OF` meant tick boxes over the author's choices or a free list the user fills in, and which one showed
  only in whether any choices were written down — so reading a variable's type needed a sibling field. Both
  shapes emitted `List<T>`; a form says `List<T>` and the widget question is asked of the row's options,
  where it belongs. Jackson binds the canonical constructor again.

  One consequence is stated plainly because it is user-visible for one release: the shape written into
  `activities.json` can no longer say *a set was declared*, so a Studio built before this change draws a
  free list where it drew tick boxes. The values are the same either way, and it goes when the file does.

### Fixed

- **A picture loads whatever directory the bot was started from.** `new ImageTemplate("src/main/resources/
  images/collect.png")` only resolved against the working directory, so a bot run from an IDE rooted
  anywhere but the project, or from its own jar, failed with `Failed to load image template`. The path as
  written is still tried first; then the same picture on the classpath, where Maven packages it
  (`images/collect.png`). The picture's size sidecar is found the same way.
- **A picture that cannot be found says where it looked**: every location tried and the working directory,
  instead of one absolute path that was only ever the first guess.

## [1.1.12] — 2026-09-19

### Added

- **Picture constants are managed by 🖼 Manage Pictures.** A `static final ImageTemplate` field is shown in
  the editor with its thumbnail and cannot be edited on the canvas, which says to use that window — the one
  that renames the file, the constant and every use of it together. A class of nothing but picture constants
  (the template's `Pictures`) is read-only as a whole.

### Fixed

- **A picture loads whatever directory the bot was started from.** `new ImageTemplate("src/main/resources/
  images/collect.png")` only resolved against the working directory, so a bot run from an IDE rooted
  anywhere but the project, or from its own jar, failed with `Failed to load image template`. The path as
  written is still tried first; then the same picture on the classpath, where Maven packages it
  (`images/collect.png`). The picture's size sidecar is found the same way.
- **A picture that cannot be found says where it looked**: every location tried and the working directory,
  instead of one absolute path that was only ever the first guess.

## [1.1.11] — 2026-09-19

### Changed

- **The Remote Pilot's install QR code points at `BotMakerDev/botmaker-pilot`**, where the app's releases
  moved on 2026-09-18. The old address still redirects, so a code printed before this still works.

## [1.1.10] — 2026-09-18

No source changes since v1.1.9; re-released for updated upstream pins.

No source changes since v1.1.8; re-released for updated upstream pins.

### Changed

- **The six parameter categories are gone** — Timing, Targets, Vision, Input, Limits, Debug. They were this
  plugin's declaration of how a bot's settings are filed, and a bot's settings are its own Java now: a
  `@Param`'s `category` is free text, so the Parameters rail lists the categories *you* wrote and nothing
  else. A project that used one keeps it, because the category was always just text on the row; what
  changes is that the six no longer appear in an empty project, offering a filing system for parameters
  that do not exist yet.
- **`SdkPlugin` no longer stores declared parameter rows.** The contract's
  `parameterDeclared(ParameterDeclaration)` is gone (studio-api, 2026-09-17): a user parameter is a
  `@Param` field in the bot's own Java and the host writes it there. This plugin's own rows — an activity's
  enable flag — are unaffected, and it still answers `parameterRows` and `parameterEdited`. Nothing in
  `api.*` changed, so no bot is affected.

## [1.1.9] — 2026-09-18

No source changes since v1.1.8; re-released for updated upstream pins.

### Changed

- **The six parameter categories are gone** — Timing, Targets, Vision, Input, Limits, Debug. They were this
  plugin's declaration of how a bot's settings are filed, and a bot's settings are its own Java now: a
  `@Param`'s `category` is free text, so the Parameters rail lists the categories *you* wrote and nothing
  else. A project that used one keeps it, because the category was always just text on the row; what
  changes is that the six no longer appear in an empty project, offering a filing system for parameters
  that do not exist yet.
- **`SdkPlugin` no longer stores declared parameter rows.** The contract's
  `parameterDeclared(ParameterDeclaration)` is gone (studio-api, 2026-09-17): a user parameter is a
  `@Param` field in the bot's own Java and the host writes it there. This plugin's own rows — an activity's
  enable flag — are unaffected, and it still answers `parameterRows` and `parameterEdited`. Nothing in
  `api.*` changed, so no bot is affected.

## [1.1.8] — 2026-09-17

### Changed

- **The six parameter categories are gone** — Timing, Targets, Vision, Input, Limits, Debug. They were this
  plugin's declaration of how a bot's settings are filed, and a bot's settings are its own Java now: a
  `@Param`'s `category` is free text, so the Parameters rail lists the categories *you* wrote and nothing
  else. A project that used one keeps it, because the category was always just text on the row; what
  changes is that the six no longer appear in an empty project, offering a filing system for parameters
  that do not exist yet.
- **`SdkPlugin` no longer stores declared parameter rows.** The contract's
  `parameterDeclared(ParameterDeclaration)` is gone (studio-api, 2026-09-17): a user parameter is a
  `@Param` field in the bot's own Java and the host writes it there. This plugin's own rows — an activity's
  enable flag — are unaffected, and it still answers `parameterRows` and `parameterEdited`. Nothing in
  `api.*` changed, so no bot is affected.

## [1.1.7] — 2026-09-16

### Added

- **Three buttons on the overlay editor's own row** — the translucent HUD Studio draws over the game now
  carries this plugin's items, so the window you are looking at is the subject of all three. **⌖ Point bot
  here** makes that window the project's capture target, written to `capture.json` through the same path the
  Capture Targets dialog's Apply uses. **✂ Picture of this** opens the capture tool against that window
  whatever the project's target is — including a project that names none, which used to make the tool refuse
  to open — and changes no file. **⏺ Record at cursor** gives the recorder back what it lost when it became a
  plugin: an *Insert at cursor* button that places the recorded lines where you were working, instead of
  handing you text to paste.

- **The Activity Flow editor is this plugin's** — 🔀 Activity Flow on the toolbar, where Studio's own 🔀 Flow
  button used to be. The canvas, the cards, the outcome ports, the wiring rules, the auto-arrange, the undo
  arrows and the loop-safety fields all came across unchanged; what changed is who owns them. It reads and
  writes `activities.json` itself, so the editor and the running bot cannot disagree about what a flow is,
  and it is the only one of the three windows over this plugin's project data that moved: a parameter is a
  `ParameterRow` the host can draw, while a flow's nodes, edges and outcomes are this plugin's own
  vocabulary.

  Two consequences worth knowing. **Studio's Project ▸ Activity Flow menu entry and its New Activity button
  in the file explorer are gone** — the toolbar item is the one way in, and adding an activity is a button on
  the canvas, which is the only place that can also say where it sits and what it reports. And the window no
  longer remembers its size between openings, which is host state a plugin has no access to.

- **The Parameters window's rows are this plugin's, not the host's.** `SdkPlugin` implements the contract's
  parameter-data surface — `parameterRows(groupId)` and `parameterEdited(edit)`. Studio parsed the project
  file itself, which meant the host knew one plugin's storage format and no second plugin could have had
  parameters at all. A plugin with no project bound answers nothing, and a group id this plugin does not own
  answers nothing — a project's parameters can now be several plugins' at once. The value a host hands back
  is **canonicalised, clamped to any declared range and pruned to the options still on offer** before it is
  stored, and the row that comes back says what was actually stored — so a window renders the value the bot
  will get rather than the text somebody typed.

  **The declaration half landed the same day**: `parameterDeclared` takes the row the host wants and answers
  the row this plugin stored — an add, a rename, a retype, new choices, a range, a category, a note, a
  visibility change or a removal, all as one call. What each costs is `ParameterStore`'s rule, so the window
  that asks needs to know nothing about what a value type is.

  **Where they are stored changed the same day.** All three methods go through
  `botmaker-plugin-basics`' `ParameterStore`, over this plugin's own folder in the project —
  `src/main/resources/plugins/com.botmaker/sdk/parameters.json`. Storing parameters was plugin #1's
  privilege only because plugin #1 owned `activities.json`; it is an ordinary plugin's file now, and any
  plugin declares parameters the same way. **A project created before this reads as having none**: nothing
  converts the old `variables` array, and nothing deletes it either, so the data is on disk and a converter
  can be written later.

- **`Settings` replaces `Wire`, and two methods replace eighteen.** The type is an argument now:

  ```java
  Duration   rest  = Settings.load("restBetween", Duration.class);
  int        health = Settings.load("minHealth", int.class);
  List<Rect> zones = Settings.loadAll("zones", Rect.class);
  boolean    on    = Settings.enabled("Mining");
  ```

  `Wire.whole`, `Wire.duration`, `Wire.area` and the fifteen others could only ever read *this* plugin's
  value types — `Wire.one(String)`'s own javadoc called itself "the escape hatch for a type this class has no
  reader for". Passing the type in makes the set open: whichever plugin introduced a type ships a
  `com.botmaker.plugin.basics.store.ValueGrammar` that reads it, and every call site is the same shape. Both
  `int.class` and `Integer.class` resolve, so you write whichever your field is.

  Everything else is unchanged. A missing file, a missing name, a name declared as another type and text that
  will not parse all answer that type's own fallback, so **a bot still never fails to start because of its own
  configuration file**. One thing throws, and it is not about the file: a type no grammar on the classpath
  claims, which is a bot compiled against a plugin it does not run with.

  The parsers are the same parsers. `internal.config.SdkGrammar` wraps the `WireText` calls the editor's own
  codecs use, so the Parameters window and the running bot cannot disagree about what `"3s500ms"` means.

- **`Images.named("ore")` is `images/ore.png`** — `Wire.image` moved to `com.botmaker.sdk.api.vision`. It
  reads a *file*, where everything else on that class read a *variable*, and it was most of why `Wire` looked
  like it did too much. A picture is vision's business.

### Removed

- **`com.botmaker.sdk.api.config.Settings` and `com.botmaker.sdk.api.config.Wire` are deleted.** A bot reads
  its own parameters from **`com.botmaker.plugin.basics.store.Settings`**, which is where the work always
  happened — the SDK classes were a facade over it holding no logic, so every answer is the one you already
  get. The change you make is the import:

  ```java
  import com.botmaker.plugin.basics.store.Settings;      // was com.botmaker.sdk.api.config.Settings

  Settings.load("minHealth", int.class);                 // unchanged
  Settings.loadAll("zones", Rect.class);                 // unchanged
  Settings.enabled("Mining");                            // unchanged
  ```

  `Settings.one`, `Settings.many` and `Settings.names` were the facade's own and are
  `ProjectValues.current().one(…)` / `.many(…)` / `.variables()` in the same package. `Wire`'s eighteen typed
  readers were already replaced by `Settings.load(name, T.class)` and `Wire.image` by `Images.named(file)`;
  those replacements are unchanged and are what the calls become.

  **This breaks a bot that imports either class, and there is no migrator for a deleted type** — only a
  compile error naming it. It is a deliberate decision, taken while `api.*` was still allowed one last
  pre-policy removal: never-delete's baseline is `v1.2.0`, which is the release this deletion is in, so the
  rule begins from a surface that no longer offers them. Nothing is removed from `api.*` after it.

  **No menu offers a settings read until `botmaker-plugin-basics` catalogues its own `Settings`** — the SDK
  may not catalogue another plugin's API, which is the same rule that moved the nine JDK value types there.
  Write the call yourself in the meantime; it compiles and runs exactly as before.

### Changed

- **A bot reads its parameters through `botmaker-plugin-basics`**, and that is the package to import if you
  call `Settings` directly rather than through `com.botmaker.sdk.api.config.Settings`:
  `com.botmaker.plugin.basics.store.Settings`. It was `com.botmaker.plugin.toolkit.config.Settings` for part
  of one day and never shipped under that name. `SdkGrammar` now reads the SDK's own eight types and
  plugin-basics' `BasicsGrammar` reads the nine JDK ones — two grammars, indexed together off the classpath,
  which is what the mechanism was built for and had never been exercised while there was one plugin.

- **The nine JDK value types are `botmaker-plugin-basics`' now** — `TEXT`, `YES_NO`, `WHOLE_NUMBER`,
  `DECIMAL_NUMBER`, `CHARACTER`, `COLOR`, `DATE`, `TIME_OF_DAY`, `DURATION`. Nothing about a whole number or
  a time of day is about automating a game; they were registered here only because this SDK was written
  first, which made having a duration variable plugin #1's privilege. **Nothing changes for a bot or for a
  stored project**: the ids are the same, `WireText`'s nine readers and their two spellers are still here and
  still public — they delegate to `com.botmaker.plugin.basics.values.JdkText`, so there is one grammar rather
  than two — and `Settings.load("rest", Duration.class)` reads exactly what it read before. What changes is
  who registers them: this SDK now declares `botmaker-plugin-basics` as an ordinary `compile`-scope
  dependency, one plugin depending on another, and contributes the eight types that really are its own
  (`ImageTemplate`, `Precision`, `Point`, `Rect`, `Size`, `Direction`, `Key`, `MouseButton`). A bot's pom
  must **not** declare `botmaker-plugin-basics` itself: Maven's nearest-wins mediation would make that entry
  outrank the one this jar brings, and the bot would run a version this SDK was never built against.

- **`ProjectData` keeps the flow and delegates the rest.** The untyped store — a variable's stored text, an
  activity's flags — is `com.botmaker.plugin.basics.store.ProjectValues` now, so every plugin can read a bot's
  parameters and not only this one. Nothing a bot writes changes and no method was removed: `value`,
  `values`, `declares`, `variables`, `enabled`, `outcomes`, `activities`, `goHome`, `popupCheck` and
  `isEmpty` all still answer here, through the store. `ProjectData.use(…)` sets the shared seam, so a test
  stubbing the model here also stubs what `Settings` reads.

  What stayed is the half that knows what the file *means*: `start`, `placed`, `maxSteps`, `stepDelayMs`
  and `routes` are `FlowModel`'s and `FlowEdgeModel`'s rules, and reading them through a second set anywhere
  else is how the editor and a running bot would come to disagree about which activity runs first.

- **The seven authoring records are `com.botmaker.sdk.authoring` again** — `ProjectModel`, `ActivityModel`,
  `VariableModel`, `FlowModel`, `FlowNodeModel`, `FlowEdgeModel`, `PresetModel`. They spent a week in the
  plugin contract (2026-08-31 to 2026-09-07). Nothing a bot writes changes; they sit beside `SdkVersion`,
  `Authoring` and `WireText`, which is where they were before and where the file they describe is read.
  `AuthoringMixins` keeps the Jackson marks out of the records regardless of which module they live in.
- `AuthoringModelTest.aStoredAnyOfWithNoSetBehindItReadsAsAnOpenList` is restored. It calls
  `VariableModel.listShapeOf`, which is package-private; the move away made it unreachable and the move back
  makes it reachable. The rule it asserts never stopped running.

- **An `ImageTemplate` no longer loads the OpenCV native when it is constructed**, only when a matcher first
  asks for its pixels. Holding a template is now something a bot does without meaning to — the value grammar
  builds one as the fallback for an unreadable image variable — and a class-initialiser load would have made
  every bot that reads *any* setting extract and link the library. Nothing about matching changes.

- Nothing a bot can see. `WireText` grew the writers for the five types whose spellings the editor had kept
  privately (`spellColor`, `spellPrecision`, `spellPoint`, `spellSize`, `spellArea`), so that reading and
  writing one stored value is one grammar rather than two — the same reason `spellDuration` is there.
  `SdkPlugin` follows `Region` to its new home in the toolkit, and `WireText`'s class
  javadoc stops describing a generator that no longer exists — it claimed a value's text was parsed "at
  generation time" and written into source as `Duration.ofMillis(5400000L)`, which stopped being true when
  the inversion was reversed between 2026-08-29 and 2026-09-02. A bot reads its own text at run time.

## [1.1.6] — 2026-09-05

### Fixed

- **The palette, the slot editors and the toolbar buttons appear when you install the SDK through
  *Manage Plugins*.** Constructing the plugin needed JavaFX, and JavaFX is `optional` in this jar — which
  means *not transitive*, so it is on the SDK's own classpath and absent from yours. A project that added
  `botmaker-sdk` as a dependency therefore got:

  ```
  ServiceConfigurationError: Provider com.botmaker.sdk.plugin.SdkPlugin could not be instantiated
    Caused by: NoClassDefFoundError: javafx/scene/Node
  ```

  which the host catches — a classpath with no loadable plugin on it is an ordinary state — leaving an empty
  palette, no name recognition, no slot editors and one line on stderr. Nothing crashed and nothing failed to
  compile. The cause was one line in the constructor registering the screen picker with the toolkit; it now
  happens where the editors are built, which only a host that has JavaFX ever asks for.

  **Found by the plugin registry's own gate**, on this plugin's first real submission, because the gate
  resolves the *published* artifact exactly as a host does. `botmaker validate --coordinate
  com.github.LiQiyeDev:botmaker-sdk:v1.1.5` reproduces it; validating a working copy never could, since an
  `optional` dependency is present on the module's own classpath.

  The rule, now held by `SdkPluginHeadlessTest`: **constructing a plugin must not link an optional
  dependency.** A headless host — `botmaker validate`, `botmaker run`, the registry's CI — is a legitimate
  host, and it is the one that decides whether a plugin may be published at all.

## [1.1.5] — 2026-09-05

### Fixed

- **`1.1.4` still does not resolve — third time, third plugin, and this one is caught by a gate rather than
  by a tag.** `botmaker-session` and `botmaker-studio-api` did build this time. `botmaker-plugin-toolkit`
  did not: it pinned `flatten-maven-plugin` 1.6.0, which declares a Maven 3.6.3 prerequisite that JitPack's
  **Apache Maven 3.6.1** cannot satisfy, so it published nothing and this jar's pom named a toolkit that
  does not exist. The toolkit and `botmaker-plugin-host` now pin 1.4.1, exactly as this module always has.

  The SDK itself is unchanged from `1.1.3`. What changed outside it is that the umbrella's `release.sh`
  gained `check_jitpack_plugins`, which reads each pinned plugin's own `<prerequisites><maven>` and refuses
  the release while nothing has been pushed — three chains have now been burned on this one failure, each
  time on a different plugin, and each time invisible locally because a developer's Maven is new enough.

## [1.1.4] — 2026-09-04

### Fixed

- **`1.1.3` still does not resolve, and this is the release that fixes it.** The upstream repair it
  announced was pinning `maven-compiler-plugin` in the modules that lacked one — and the pin named 3.13.0,
  which the plugin's own Maven prerequisite (raised to 3.6.3 in 3.12.0) puts out of reach of JitPack's
  Maven. So `botmaker-session` and `botmaker-studio-api` failed to build again, one line later, and this
  jar's pom went on naming versions that do not exist. Every module now pins **3.11.0**, the version
  `botmaker-shared` has always used. Nothing in the SDK itself changed between `1.1.3` and this release.

## [1.1.3] — 2026-09-04

### Fixed

- **Installing the SDK through *Project ▸ Manage Plugins* now gives you a working palette.** It did not.
  The SDK is a library *and* Studio's plugin #1, and its plugin half extends `AbstractStudioPlugin` from
  `botmaker-plugin-toolkit` — which this pom declared `<optional>true</optional>`. `optional` means **not
  transitive**, so a project that added `botmaker-sdk` as a dependency got the plugin classes without the
  classes they extend. Studio loads plugins off your project's own resolved classpath, so `ServiceLoader`
  threw `NoClassDefFoundError` while constructing the plugin, Studio caught it — correctly; a project with
  no plugin on its classpath is an ordinary state — and you got an empty palette, no name recognition, no
  slot editors and one line on stderr. The toolkit is an ordinary dependency now, so it travels with the
  SDK wherever the SDK is resolved.

  It costs a headless bot 106 KB it never links. The toolkit has no dependencies of its own and its JavaFX
  is `provided`, so **nothing follows it onto a bot's classpath** — no JavaFX, no window toolkit, nothing
  new to download for the machine a bot actually runs on. A project created by Studio is unchanged either
  way: its pom already declared the toolkit itself.

- **Resolvable from JitPack again.** `v1.1.2` published a pom naming `botmaker-session` and
  `botmaker-studio-api` versions that had never been built there: neither of those modules pinned
  `maven-compiler-plugin`, and JitPack's Maven defaults it to 3.1, which predates
  `maven.compiler.release` and builds with `source 5`. Every module in the chain pins it now.

## [1.1.2] — 2026-09-02

- **Your bot now builds and runs on Java 25 (LTS), with JavaFX 25.0.4 behind the editors.** This is the one
  change here you have to act on: a project pinned to this SDK needs a JDK 25 or newer, and a bot run on an
  older JVM fails at class load with `UnsupportedClassVersionError` rather than at compile time. Nothing in
  `com.botmaker.sdk.api` moved — never-delete still holds — so once your JDK is new enough there is nothing
  to change in your code.

## [1.1.1] — 2026-09-02

- **Branching on what was found is a chain of calls now — `found.when(…).when(…).otherwise(…)`.** Deciding
  what to do about a *combination* of templates is what `Matches` exists for, and until now the only ways to
  write it were an `if`/`else if` chain or a Java 21 guarded switch the editor built for you:
  ```java
  ImageFinder.whileFindAny(POPUPS, found -> {
      found.when(m -> m.hasAny(MAIL, GIFT),             () -> ImageClicker.click(CLAIM))
           .when(m -> m.hasAll(CHEST) && !m.hasAny(AD), () -> ImageClicker.click(CHEST))
           .otherwise(                                   () -> Debug.log("nothing to do"));
  });
  ```
  It reads the way the switch did — **at most one branch runs**, and a later test is not even evaluated once
  one has matched — and every predicate sees the same frame, so two branches asking about the same instant
  cannot disagree. `otherwise` is optional; a chain that ends without one does nothing when nothing matched.
  Both older forms keep working and compiling; nothing you have written changes.

  The reason for the new shape is worth one line, because it is why the editor gets better: a `switch` is a
  language construct, so everything about it — the type name, the pattern variable, the guard, the mandatory
  `default` — had to be spelled by whoever wrote the editor. These are ordinary methods, so the editor offers
  them, draws them and edits their predicates with the machinery it already has for every other call.

- **You write an activity as a call now — `Activities.define`.** An activity is created on the Activity Flow
  canvas; what it *does* is this, written wherever you like:
  ```java
  Activities.define("Mining", ctx -> {
      if (bagFull()) return ctx.outcome("BAG_FULL");
      mineOnce();
      return ctx.done();
  });
  ```
  Both names are dropdowns in the editor, filled from your own canvas — the activities it holds, and the
  outcomes it declares — and both stay typeable, so you can write a body before you have drawn the activity. **An activity with no `define` call is
  not an error** — it behaves exactly like one you switched off and follows its `DISABLED` wire, so you can
  draw a whole flow before writing any of it. Two things to know: a misspelled outcome is not a compile error
  (it is reported, and behaves like an outcome you never wired), and renaming an activity on the canvas does
  not rename the string in your code.

- **Remote Pilot ships with the SDK now.** The 🎮 Pilot button, the phone pairing, the private-display
  controls and everything behind them come from the SDK rather than from Studio. For you that changes one
  thing: a project that does not depend on the BotMaker SDK has no Pilot button. Everything else — the
  pairing URL, the QR codes, Interact, background mode — works exactly as before, with one cost the first
  time: the pairing token moved with the feature, so an already-paired phone has to scan the QR code once
  more.

- **The picture library ships with the SDK now, as 🖼 Manage Pictures.** Renaming, retagging, replacing,
  deleting, importing and exporting the pictures your bot looks for were an editor window; they are the SDK's,
  beside ✂ Capture Templates on the toolbar. Nothing about what it does has changed, **including the part that
  edits your code**: renaming a picture still finds every block that names it and carries them along, and
  deleting one that is still in use still lists the uses and offers to point those blocks at another picture
  first — with the enclosing functions marked for review, because that one changes what your bot watches for.
  A rename is not marked, because it is not a change: it is the same picture under a new name.

  What moved underneath is worth one line, since it is why any plugin can now do this: rewriting your Java is
  the editor's job and it stays the editor's job. What the SDK supplies is only the knowledge that `ore.png`
  is written `Templates.ORE` — the editor no longer knows that, and never needed to.

- **Your capture targets are one list now, in `capture.json`.** The screens, windows and emulators you set up
  as targets were kept in the editor's own settings, while the one your bot actually looks at was kept
  separately in `botmaker-project.properties` — so the two could drift apart with nothing to tell you. The
  list is a project file the SDK owns, like `activities.json`, and the default target is what your bot
  resolves. Existing projects are migrated the first time they are saved; nothing you have set up is lost.

- **Bots with `Activity` subclasses keep working, unchanged.** Both kinds of activity share one registry, so
  `Activity.disable("Mining")` still finds either.

- **BotMaker writes none of your bot's Java any more.** Not the entry point, not `GoHome`, not `Popups`, not
  an activity's file. A project's structure is yours: the SDK owns the data files your bot reads back at run
  time (`activities.json`, `botmaker-project.properties`, the placeholder image) and nothing else. Existing
  projects are untouched — the files you already have keep compiling and are yours to edit, rename or delete.

- **Your bot can read its own settings by name — `Wire`.** `Wire.whole("minHealth")`,
  `Wire.duration("restBetween")`, `Wire.template("healthBar")`, `Wire.enabled("Mining")`: the values you set
  in the editor, read at run time by the name you gave them, one reader per type. **Nothing has been taken
  away** — the generated `Parameters` and `Activities` classes still work exactly as before, and this is the
  first half of letting a later release stop generating them. Two things worth knowing before you use it: a
  misspelled name is not a compile error (`Wire.whole("minHelath")` compiles and answers `0`), and **nothing
  here can throw** — a missing file, a missing name and a value that will not parse all fall back, because a
  bot must never fail to start because of its own configuration file.

- **BotMaker no longer writes five of your bot's nine files.** `Activities`, `Parameters`, `Templates`,
  `ActivityRegistry` and `FlowDriver` were rewritten every time you ticked a box, changed a value, captured a
  picture or moved a wire. None of them is generated any more, because all five said only what your project's
  own `activities.json` already said. **A new project gets four files: your entry point, `GoHome`, `Popups`,
  and one class per activity — every one of them yours to edit, none of them ever overwritten.**

- **`FlowGraph.run(YourBot.class, GoHome.INSTANCE::execute)` walks the flow you drew.** It replaces the
  generated `FlowDriver` and `ActivityRegistry` together: the start node, the wires, the step budget and the
  pause between activities all come from `activities.json`, and your activities are found beside your entry
  point at `<your package>.activities.<Name>`. Redrawing the canvas now changes no Java at all.
  `FlowGraph.of` / `.node` / `.route` are **deprecated but still work** — a bot with a hand-built or an
  already-generated table keeps running untouched.

- **`Wire.image("ore")` names a picture** — the replacement for `Templates.ORE`. Adding a picture to your
  project is no longer a source edit.

- **What this costs you, stated plainly.** `Parameters.minHealth` was an `int` field and misspelling it was a
  compile error; `Wire.whole("minHealth")` answers `0`. The one place you write a name by hand keeps its
  compiler — `return Outcome.BAG_FULL;` is still checked against an enum the editor maintains for you.

- **An existing bot is not touched.** If your project already has those five files, they stay exactly where
  they are and go on working. They are ordinary source you own now: nothing rewrites them, and nothing
  deletes them. Move to `Wire` and `FlowGraph.run` when you feel like it, or never.

- **Internal: the plugin-side code is smaller, and the generic half of it is the toolkit's.** `Slots`, the
  call-site matching, the bounded-number pill and the editor test stubs moved to
  `botmaker-plugin-toolkit`; `SdkPlugin` extends its new `AbstractStudioPlugin`, which also makes the
  52-facade palette reflection lazy rather than running it when `ServiceLoader` constructs the plugin.
  **Nothing under `com.botmaker.sdk.api` changed** and no behaviour did; a bot resolves nothing new.

- **The SDK now ships the editors for its own types.** The controls that stand in for a typed-out expression
  — drag a region on screen rather than write `new Rect(12, 40, 300, 80)` — used to live in Studio, which
  meant Studio had to know what an SDK type looked like. They are ordinary plugin contributions now
  (`com.botmaker.sdk.internal.plugin.editors`), reached exactly as any other plugin's would be. **Nothing
  changes for a bot**: the editors are `<optional>` dependencies alongside JavaFX and the widget toolkit, so
  they are in the jar and never linked on a bot's classpath — a bot is a headless program and must not resolve
  JavaFX. **Eight have moved** in this release: `Rect`, `Point` and `Size`; the Steam and Epic launch ids,
  the program path and the launch options of a `Game.launch…` call; the bounded `BotSettings` setters; and the
  wait length. The rest follow in the next.
- **The wait editor is now the same control in both places you meet one.** The Parameters window and a block
  in your bot's source used to have separate duration editors that had to be kept saying the same thing;
  there is one now, and it draws as four boxes in the window and as a pill that opens them on a block. What it
  writes is unchanged — the shortest form that says what you chose (`Duration.ofSeconds(2)`, not
  `ofMillis(2000)`), and an untouched value comes back exactly as it was written, so opening the editor and
  pressing OK never rewrites your source.
- **The launch and settings editors only appear where they mean something.** A Steam app id, a program path
  and a launch flag are all `String`, so these are chosen by the *call* they sit in rather than by their type
  — which is why they are offered on a `Game.launchSteam(…)` argument and not on every text field in the
  Parameters window.
- **What you read on a collapsed picker is unchanged, including the awkward cases** — a half-written
  `new Point(10)` still reads `10, 0`, a slot holding `bounds` still shows `bounds` rather than claiming
  `0, 0`, and a `long` literal keeps its value. Those were pinned by a Studio test and are pinned by an SDK
  one now.
- **OCR tuning is part of the SDK's API now.** `OcrOptions`, `OcrLanguage` and `TextResult` moved out of
  `botmaker-shared` into `com.botmaker.sdk.api.vision`, so the options you pass to `Text.read`, `Text.find`
  and friends are versioned like everything else you write down — and covered by the same
  `@ReplacedBy`/`@Replaces` machinery if they ever change spelling. **Update your imports**: any
  `import com.botmaker.shared.ocr.OcrOptions;` (or `OcrLanguage`/`TextResult`) becomes
  `com.botmaker.sdk.api.vision.…`. Studio repoints them for you on open; a bot built by hand needs the edit.
  Nothing else about OCR changed — same engine, same tuning knobs, same bundled languages.
- **`@Since`, `@ReplacedBy` and `@Replaces` moved to the plugin contract**, from
  `com.botmaker.sdk.api.meta` to `com.botmaker.plugin.api.meta`. They describe how *any* library keeps faith
  with the code that calls it, not something particular to this SDK, and the same annotation processor now
  checks them for any plugin. **If your bot writes `@Since` down** — most do not — change the import to
  `com.botmaker.plugin.api.meta.Since`; the old spellings still work for this whole minor, marked deprecated
  and pointing at the new ones, so Studio's *Modernise…* will do it for you. Nothing about what they mean
  changed, and this is the first rename the pointer pair has carried for itself.
- `TextResult.bounds()` is now an `api.geometry.Rect` instead of a `java.awt.Rectangle`, so it matches every
  other box the SDK hands you: `.x()`, `.y()`, `.width()`, `.height()` rather than public fields.
- **The block palette is the SDK's answer now.** The SDK ships a catalog of what it offers Studio's menus —
  which types, in which order, under which icon, and which of their members. A bot pinned to an older SDK is
  offered that catalog narrowed to what *its own* jar actually contains, so a newer Studio never proposes a
  method your pinned SDK does not have. Nothing changes in your bot's code, and nothing new is on its
  classpath: the catalog is served to the editor, never called by a bot.
- Practically, this restores the curation that `@Palette` used to carry and that was lost when the annotation
  was deleted — the menus have been offering every public method of every facade since then, and go back to
  offering the ones worth offering once Studio reads the catalog.

- **Your parameters are real values now, not text read at startup.** `Parameters.REST` used to be
  `Wire.duration(Wire.one("REST"))` — the bot opened `activities.json` when it launched and parsed `"1h30m"`
  out of it. It now says `java.time.Duration.ofMillis(5400000L)`, written when the file was generated. Your
  bot starts faster, cannot fail to start because a value in that file is malformed, and reads like something
  a person wrote. **`Wire` and the runtime config store are deleted**; `activities.json` is still your
  project's data, but nothing reads it while the bot runs.
- **One thing to know if you edit generated files by hand:** changing a value inside `Parameters.java` now
  lasts exactly until the next save. It always said "do not edit"; the difference is that a *value* is one of
  the things it means. Change it in Project ▸ Parameters, which also keeps the file beside it in step.
- **Your activity switches are no longer `final`.** `public static boolean Mining` rather than
  `public static final boolean Mining`. This is what stops `while (Activities.Mining) { … }` from becoming an
  "unreachable statement" compile error in *your* code when you untick that activity — a folded constant
  `false` makes the loop body dead. As a side effect you may now assign to one at run time; nothing objects.
- **Your project's values move to their own file.** `Activities` used to hold two unrelated things under one
  name — an activity's on/off switch and every value you configured — so `Activities.restDelay` sat beside
  `Activities.Mining` with nothing to tell them apart. The switches stay in `Activities`; the values are now
  `Parameters`. **You do not have to do anything:** Studio splits the two files and repoints every
  `Activities.<value>` in your own code the first time it opens the project, taking a Project History snapshot
  first. Nothing is marked for review, because nothing changed except the name in front of the dot.
- **The scaffold's two-author negotiation is gone.** The per-hole generation numbers, the surface ledgers and
  the pre-write refusal that existed to keep Studio and the SDK in step have been removed. They were the price
  of a file the two repositories co-authored; the SDK is becoming the generator, so there is nothing left to
  negotiate. Nothing in your bot changes.
- **The scaffold templates no longer ship in the jar.** `botmaker-templates/` and its `manifest.txt` are gone,
  along with the `@Template` annotation. They were the text Studio filled in to write your `Activities.java`,
  `Parameters.java`, `FlowDriver.java` and `ActivityRegistry.java`; that job moves into this SDK, where the
  files can be checked against the API they call in the same build. **Nothing in an existing bot changes** —
  the generated files already in your project are ordinary Java and keep compiling, running and being edited
  by hand. What is temporarily unavailable is Studio *rewriting* them: until the SDK ships its own generator,
  **New Project and Save Activity Flow are refused**, by name, with the reason.
- **`@Palette` and `@Scaffolding` are removed from `api.meta`.** Neither was ever something a bot wrote down —
  they told Studio which members to offer in its menus and which it wrote into generated files. Until the SDK
  serves the palette itself, Studio's menus simply offer everything public. The four pointer annotations
  (`@ReplacedBy`, `@Replaces`, `@Since`) are untouched.
- **The SDK now owns `activities.json`.** New package `com.botmaker.sdk.api.authoring`: your project's
  activities, variables, flow and presets are read and written here, against one schema with one owner,
  instead of by whichever editor happened to open the file. **Nothing in your bot changes and nothing in your
  project file changes** — the format is the same one you already have, including the two spellings it has
  carried over its life, both of which still load. What this buys you arrives next: the generator that writes
  your project's Java lives beside the API that Java calls, and is checked against it in the same build.
  Every entry point takes the SDK version your bot pins as its first argument, so an editor bundling a newer
  SDK than yours generates for *your* version or says plainly that it cannot.

## [1.1.0] — 2026-08-24

The 1.1.0 contract release. **This is the last window in which `api.*` moves freely** — from 1.1.0 the SDK is
under real semver and nothing is removed without a deprecation release naming its replacement
(`docs/refactor/21-api-compat.md`). Existing bots take plain compile errors for the moves below; Studio
repairs the imports on open.

- **`api` is reorganised and the root is empty.** `Point`/`Rect`/`Size`/`Direction` → `api.geometry`, the
  meta annotations → `api.meta`, `Session`/`BotSettings` → `api.bot`, `Time`/`BotMaker`/`Debug` → `api.util`.
  The rule it encodes: *`api` is what a bot can write down.* Eleven types a bot could only ever **receive**
  (`Desktop`, `Monitor`, `NamedWindow`, `SessionSource`, the six `api.observe` types) moved to `internal`,
  and `Screen` — which had no callers and was not even a `CaptureSource` — is gone.
- **`Point`, `Rect` and `Size` are records of `int`s.** They were mutable clones of `org.opencv.core.*` with
  public `double` fields and no `equals`, so `p1.equals(p2)` in a bot was an identity comparison.
- **`VisionContext` is `Vision`, and the accessors dropped `get`.** `MatchResult`, `ColorMatch`, `TextMatch`,
  `ImageTemplate`, `Rect` and `Vision` read as `m.confidence()`, not `m.getConfidence()`; mutators keep `set`.
- **A move can now be written down, at both ends.** `@ReplacedBy` on the deprecated element and `@Replaces`
  on the survivor, plus `note()` (the author's own sentence, shown to the user verbatim),
  `behaviourChanged()` (the flag for a redirect that keeps its shape but changes what it does) and `@Since`.
  `@ReplacedBy.value()` is a `String[]` with a parallel `whens()`, so **a member that became two** is
  expressible and Studio can ask, per call site, which one that call meant.
- **`@Palette` curates the menus without shrinking the API.** A public method with no `@Palette` stays public,
  supported and callable — it is simply not proposed in Studio's palette. 18 facades and 10 value types are
  curated; a jar with no `Palette` class at all is treated as uncurated and offers everything, exactly as
  before.
- **The files BotMaker generates for you now come out of this jar.** The entry point, `GoHome`, `Popups`,
  `ActivityRegistry`, `Activities`, `FlowDriver` and the activity stub ship inside the SDK as templates;
  Studio fills in what is true about *your* project and nothing else. What you get from that: the frame of
  every generated file is compiled and tested by the SDK's own build, and a Studio older than your SDK still
  writes files that compile, because anything it does not recognise stays at the SDK's own default.
- **Your Activity Flow is a table, not a generated `switch`.** `api.flow.FlowGraph` (with `PopupCheck` and
  `Recovery`) holds the graph, and the walk itself — the loop, the step budget and its give-up message, the
  watchdog tick, the delay between steps — is the SDK's, so it is the same in every bot and it is tested:
  branch, join, loop back, an outcome left unwired, a disabled activity falling through, an empty flow.
  `FlowDriver` keeps `MAX_STEPS` and `STEP_DELAY_MS` as your two knobs.
- **Your stored parameters are read by the SDK.** `api.config.Wire` is one reader per storable type and the
  loader behind it is compiled code, replacing ~150 lines of parser bodies that used to be generated into
  every `Activities` class as text. Every reader is total — an unreadable value falls back to a default, so a
  bot never fails to start because of its own configuration file. **The `1h30m` grammar now exists once**: it
  used to be written twice, once in the editor and once as generated text, with nothing able to compare them.
- **`@Scaffolding`** marks the members those templates use, so a release that moves one says so before you
  commit to the upgrade instead of failing half-way through it.
- **BotMaker Studio requires this version or newer** from its next release, for the generated files only: an
  older bot still opens, builds and runs, but its Activity Flow cannot be saved until *Project ▸ Upgrade SDK…*
  moves it here. The upgrade re-renders `FlowDriver` and `Activities` in the new shape and leaves everything
  you wrote yourself untouched.
- **The deprecation promise is now enforced, not just written down.** From this release the build refuses to
  delete anything from `api.*` that the previous release did not already mark `@Deprecated` — so a member you
  call cannot vanish between two versions without one release in which your compiler warned you about it
  first. (For maintainers: a committed `api-surface.txt` and `ApiSurfaceTest`.)
- The method audit (`docs/refactor/22-api-audit.md`) removed the type leaks and duplicated fields it found.

## [1.0.26] — 2026-08-22

- Build fix only: `flatten-maven-plugin` pinned to 1.4.1. 1.6.0 needs a Maven newer than JitPack's, so
  v1.0.25's own build never produced an artifact.

## [1.0.25] — 2026-08-22

- **A generated bot resolves on a clean machine again.** Every published SDK pom up to v1.0.24 declared
  `botmaker-shared:0.0.0-SNAPSHOT` — invisible on a dev box (whose `~/.m2` always has one) and fatal
  everywhere else. The pom is now flattened at publish time with the real shared/session tags baked in, and
  the JitPack build *requires* those pins rather than defaulting them.

## [1.0.24] — 2026-08-22

- Re-tagged so JitPack rebuilt the SDK against a new shared/session. No source change.

## [1.0.23] — 2026-08-21

- Re-tagged so JitPack rebuilt the SDK against a new shared/session. No source change.

## [1.0.22] — 2026-08-21

- **Three click verbs, and a template that names itself** — plus clicking what a group check already found,
  instead of searching for it a second time.
- **The mouse gained the two buttons under your thumb** (back/forward).
- **The observer API sees gestures, not just clicks**, and a debug run reads as a narrative rather than a log.
- An emulator ref's liveness stopped being "is the socket open"; the ambient capture source skips a session
  whose pixels are not on X11; an empty `ImageTemplateGroup` is legal and matches nothing.
- A bot logs the size of its display and where that size came from.

## [1.0.21] — 2026-08-04

- **`Time`** facade; the project's default capture source is honoured; launch-wait wiring.

## [1.0.20] — 2026-08-02

- **`Precision`**: `Tolerance` and `MinMatch` collapsed into one type, so a call carries one knob instead of
  two that could disagree.
- **`BotSettings`** replaced `ClickConfig` and is seeded from the project's own settings, so tuning lives in
  the project rather than in generated source.
- `Bot.start` supplies the launch step; `Mouse` stops discarding clicks made inside a private session; the
  session stack is resolved from `botmaker-session`.

## [1.0.19] — 2026-07-19

- **`Text`**, the OCR facade, with `findFuzzy` for edit-distance matching.
- **The emulator facade**, `Target`/`LaunchTarget`, and Epic Games launching.
- `Bot.start` became the sole public entry point; debug output moved behind one `Debug` switch.

## Earlier

v1.0.18 and below predate this file. `ROADMAP.md` has the dated log.
