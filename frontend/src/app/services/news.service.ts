import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { PageResponse } from '../models/page-response';
import { Observable } from 'rxjs';
import { Story } from '../models/story';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class NewsService {
    private readonly http = inject(HttpClient);
    private readonly url = environment.apiBaseUrl + '/api/news';

    getNews(page: number, limit: number): Observable<PageResponse<Story>> {
        return this.http.get<PageResponse<Story>>(this.url, { params: { page, limit } });
    }
}
