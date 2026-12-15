import { Component, input } from "@angular/core";
@Component({
  selector: "app-icon",
  standalone: true,
  template: `<svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.7"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path [attr.d]="paths[name()] || paths['spark']" />
  </svg>`,
})
export class Icon {
  name = input("spark");
  paths: Record<string, string> = {
    mic: "M12 15a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3Z M5 10v2a7 7 0 0 0 14 0v-2 M12 19v3 M8 22h8",
    grid: "M3 3h7v7H3Z M14 3h7v7h-7Z M3 14h7v7H3Z M14 14h7v7h-7Z",
    chart: "M4 4v16h17 M8 15l4-5 4 3 5-8",
    history: "M3 11a9 9 0 1 1 2 7 M3 4v7h7 M12 7v5l3 2",
    people:
      "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8 M22 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75",
    book: "M12 5C9 3 5 3 2 4v15c4-1 7-1 10 1 3-2 6-2 10-1V4c-3-1-7-1-10 1Z M12 5v15",
    chat: "M21 11a8 8 0 0 1-8 8H7l-5 3 1-6a8 8 0 1 1 18-5Z M7 10h10 M7 14h6",
    presentation: "M4 3h16v11H4Z M12 14v7 M7 21l5-4 5 4 M8 7h8 M8 10h5",
    clock: "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z M12 6v6l4 2",
    arrow: "M5 12h14 M13 6l6 6-6 6",
    back: "M19 12H5 M11 6l-6 6 6 6",
    check: "M5 12l4 4L19 6",
    logout: "M9 21H4V3h5 M10 12h12 M18 8l4 4-4 4",
    headphones: "M3 14v-3a9 9 0 0 1 18 0v3 M3 13h4v8H3Z M17 13h4v8h-4Z",
    shield: "M12 2 3 6v6c0 5 9 10 9 10s9-5 9-10V6Z M8 12l3 3 5-6",
    plus: "M12 5v14 M5 12h14",
    close: "M6 6l12 12 M18 6 6 18",
    menu: "M4 6h16 M4 12h16 M4 18h16",
    eye: "M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z",
    spark: "M12 3l2.4 6.6L21 12l-6.6 2.4L12 21l-2.4-6.6L3 12l6.6-2.4Z",
    search: "M21 21l-5-5 M18 10a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z",
    trash: "M3 6h18 M9 6V3h6v3 M5 6l1 15h12l1-15 M10 10v7 M14 10v7",
    stop: "M6 6h12v12H6Z",
    info: "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z M12 11v6 M12 7h.01",
    copy: "M8 8h13v13H8Z M16 8V3H3v13h5",
    globe:
      "M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20Z M2 12h20 M12 2a20 20 0 0 0 0 20 20 20 0 0 0 0-20",
    lock: "M5 10h14v11H5Z M8 10V6a4 4 0 0 1 8 0v4",
    refresh: "M20 7a9 9 0 1 0 1 9 M20 2v5h-5",
    chevron: "M9 5l7 7-7 7",
    download: "M12 3v12 M7 10l5 5 5-5 M4 16v5h16v-5",
  };
}
