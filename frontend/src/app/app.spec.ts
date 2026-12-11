import { TestBed } from '@angular/core/testing';
import { App } from './app';
import { provideRouter } from '@angular/router';

describe('App', () => {
    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [App],
            providers: [provideRouter([])],
        }).compileComponents();
    });

    it('render_always_showsAppName', async () => {
        const fixture = TestBed.createComponent(App);
        await fixture.whenStable();
        const compiled = fixture.nativeElement as HTMLElement;
        expect(compiled.querySelector('h1')?.textContent).toContain('World View');
    });

    it('render_always_logoLinksHome', async () => {
        const fixture = TestBed.createComponent(App);
        await fixture.whenStable();
        const compiled = fixture.nativeElement as HTMLElement;
        expect(compiled.querySelector('.brand')?.getAttribute('href')).toBe('/');
    });

    it('render_always_showsSourceTabs', async () => {
        const fixture = TestBed.createComponent(App);
        await fixture.whenStable();
        const compiled = fixture.nativeElement as HTMLElement;
        const tabs = compiled.querySelectorAll('.tab');
        expect(tabs).toHaveLength(2);
        expect(tabs[0]?.getAttribute('href')).toBe('/news/npr');
        expect(tabs[1]?.getAttribute('href')).toBe('/soon');
        expect(tabs[1]?.getAttribute('aria-label')).toBe('Coming Soon');
    });
});
