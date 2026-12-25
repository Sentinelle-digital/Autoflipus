import { SafeImage } from '../ui/SafeImage';

interface PageHeaderBlockProps {
  title: string;
  subtitle: string;
  image: string;
}

export function PageHeaderBlock({ title, subtitle, image }: PageHeaderBlockProps) {
  return (
    <section className="relative overflow-hidden bg-[#070908] pb-16 pt-36 sm:pb-24 sm:pt-44">
      <SafeImage
        src={image}
        alt=""
        loading="eager"
        className="absolute inset-0 h-full w-full object-cover object-[50%_62%] opacity-60 lg:left-auto lg:right-0 lg:w-[68%] lg:opacity-100"
      />
      <div
        aria-hidden="true"
        className="absolute inset-0 bg-[linear-gradient(0deg,#070908_0%,rgba(7,9,8,0.35)_60%,rgba(7,9,8,0.7)_100%)] lg:bg-[linear-gradient(90deg,#070908_32%,rgba(7,9,8,0.72)_55%,rgba(7,9,8,0.1)_100%),linear-gradient(0deg,#070908_0%,rgba(7,9,8,0)_35%)]"
      />
      <div className="relative z-10 mx-auto max-w-[1380px] px-5 sm:px-8 lg:px-10">
        <h1 className="hero-in max-w-3xl font-display text-[clamp(2.4rem,4.8vw,4.3rem)] font-semibold leading-[1] tracking-[-0.045em] text-white">
          {title}
        </h1>
        <p className="hero-in mt-6 max-w-xl text-lg leading-relaxed text-[#D5DCD8] [animation-delay:120ms]">
          {subtitle}
        </p>
      </div>
    </section>
  );
}
