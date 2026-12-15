import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { NewsService } from './news.service';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { environment } from '../../environments/environment';
import { PageResponse } from '../models/page-response';
import { Story } from '../models/story';

describe('NewsService', () => {
    let service: NewsService;
    let httpTesting: HttpTestingController;
    beforeEach(async () => {
        TestBed.configureTestingModule({
            providers: [provideHttpClient(), provideHttpClientTesting()],
        });
        service = TestBed.inject(NewsService);
        httpTesting = TestBed.inject(HttpTestingController);
    });
    afterEach(() => httpTesting.verify());

    it('getNews_pageAndLimit_sendsGetWithParams', () => {
        service.getNews(2, 5).subscribe();
        const req = httpTesting.expectOne((r) => r.url === environment.apiBaseUrl + '/api/news');
        expect(req.request.method).toBe('GET');
        expect(req.request.params.get('page')).toBe('2');
        expect(req.request.params.get('limit')).toBe('5');
        req.flush({});
    });

    it('getNews_serverReturnsPage_returnsSamePage', () => {
        const fakePage: PageResponse<Story> = {
            items: [
                {
                    id: 0,
                    title: 'TEST_2',
                    summary: 'This is second test',
                    link: 'http://www.test.com',
                    sourceName: 'NPR',
                    publishedAt: '2026-11-20T14:03:00Z',
                },
            ],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
            hasNext: false,
        };
        let result: PageResponse<Story> | undefined;
        service.getNews(0, 20).subscribe((page) => (result = page));
        const req = httpTesting.expectOne((r) => r.url === environment.apiBaseUrl + '/api/news');
        req.flush(fakePage);
        expect(result).toEqual(fakePage);
    });
});
