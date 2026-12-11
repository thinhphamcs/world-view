import { TestBed } from '@angular/core/testing';
import { NewsList } from './news-list';
import { NewsService } from '../../services/news.service';
import { PageResponse } from '../../models/page-response';
import { Story } from '../../models/story';
import { of, throwError } from 'rxjs';

describe('NewsList', () => {
    const fakeNewsService = { getNews: vi.fn() };
    const fakePage: PageResponse<Story> = {
        items: [
            {
                id: 0,
                title: 'TEST_2',
                summary: 'This is second test',
                link: 'http://www.test.com/story-2',
                sourceName: 'NPR',
                publishedAt: '2026-11-20T14:03:00Z',
            },
            {
                id: 1,
                title: 'TEST_3',
                summary: 'This is third test',
                link: 'http://www.test.com/story-3',
                sourceName: 'NPR',
                publishedAt: '2026-11-20T14:03:00Z',
            },
        ],
        page: 0,
        size: 20,
        totalElements: 2,
        totalPages: 1,
        hasNext: false,
    };
    beforeEach(async () => {
        await TestBed.configureTestingModule({
            imports: [NewsList],
            providers: [{ provide: NewsService, useValue: fakeNewsService }],
        }).compileComponents();
    });

    it('render_firstPageLoaded_showsEachStory', async () => {
        fakeNewsService.getNews.mockReturnValue(of(fakePage));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelectorAll('article').length).toBe(2);
        expect(page.querySelector('.story-title')?.textContent).toContain('TEST_2');
        expect(page.querySelector('.story-title a')?.getAttribute('href')).toBe(
            'http://www.test.com/story-2',
        );
    });

    it('render_hasNextTrue_showsLoadMore', async () => {
        fakeNewsService.getNews.mockReturnValue(of({ ...fakePage, hasNext: true }));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelector('.load-more')).not.toBeNull();
    });

    it('render_hasNextFalse_hidesLoadMore', async () => {
        fakeNewsService.getNews.mockReturnValue(of(fakePage));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelector('.load-more')).toBeNull();
    });

    it('loadMore_clicked_appendsNextPage', async () => {
        const secondPage: PageResponse<Story> = {
            ...fakePage,
            items: [
                {
                    id: 7,
                    title: 'TEST_7',
                    summary: 'This is seventh test',
                    link: 'http://www.test.com/story-7',
                    sourceName: 'NPR',
                    publishedAt: '2026-11-20T14:03:00Z',
                },
            ],
            page: 1,
        };
        fakeNewsService.getNews.mockReturnValueOnce(of({ ...fakePage, hasNext: true }));
        fakeNewsService.getNews.mockReturnValueOnce(of(secondPage));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        (page.querySelector('.load-more') as HTMLButtonElement).click();
        await fixture.whenStable();
        expect(page.querySelectorAll('article').length).toBe(3);
        expect(fakeNewsService.getNews).toHaveBeenCalledWith(1, 20);
    });

    it('loadMore_requestFails_showsError', async () => {
        fakeNewsService.getNews.mockReturnValue(throwError(() => new Error('Server down')));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelector('.error')).not.toBeNull();
    });

    it('render_lastPage_showsCaughtUpWithSource', async () => {
        fakeNewsService.getNews.mockReturnValue(of({...fakePage, items: [{...fakePage.items[0], sourceName: 'PBS'}]}));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelector('.caught-up')?.textContent).toContain('caught up on PBS');
    });

    it('render_requestFails_hidesCaughtUp', async () => {
        fakeNewsService.getNews.mockReturnValue(throwError(() => new Error('Server down')));
        const fixture = TestBed.createComponent(NewsList);
        await fixture.whenStable();
        const page = fixture.nativeElement as HTMLElement;
        expect(page.querySelector('.caught-up')).toBeNull();
    });
});
