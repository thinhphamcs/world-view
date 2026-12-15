import { Component, inject, OnInit, signal } from '@angular/core';
import { NewsService } from '../../services/news.service';
import { Story } from '../../models/story';
import { DatePipe } from '@angular/common';

@Component({
    selector: 'app-news-list',
    imports: [DatePipe],
    templateUrl: './news-list.html',
    styleUrl: './news-list.scss',
})
export class NewsList implements OnInit {
    private readonly newsService = inject(NewsService);
    protected readonly stories = signal<Story[]>([]);
    protected readonly hasNext = signal(false);
    protected readonly error = signal(false);
    private readonly limit = 20;
    private nextPage = 0;
    ngOnInit(): void {
        this.loadMore();
    }
    protected loadMore(): void {
        this.newsService.getNews(this.nextPage, this.limit).subscribe({
            next: (page) => {
                this.stories.update((old) => [...old, ...page.items]);
                this.hasNext.set(page.hasNext);
                this.nextPage++;
            },
            error: () => {
                this.error.set(true);
            },
        });
    }
}
